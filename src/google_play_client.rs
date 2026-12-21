use crate::api_error::ApiError;
use googleplay_protobuf::DetailsResponse;
use gpapi::{AppListing, DownloadInfo, Gpapi, SessionState};
use std::str::FromStr;
use worker::console_error;

/// Failure from gpapi, kept typed so callers can tell a rejected session
/// (`gpapi::error::is_auth_failure`) from other failures before classifying it.
pub type UpstreamError = Box<dyn std::error::Error + Send + Sync>;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Channel {
    Stable,
    Beta,
    Alpha,
}

impl std::fmt::Display for Channel {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::Stable => write!(f, "stable"),
            Self::Beta => write!(f, "beta"),
            Self::Alpha => write!(f, "alpha"),
        }
    }
}

impl FromStr for Channel {
    type Err = String;

    /// Parse a channel name (case-insensitive).
    fn from_str(s: &str) -> Result<Self, Self::Err> {
        match s.to_lowercase().as_str() {
            "stable" => Ok(Self::Stable),
            "beta" => Ok(Self::Beta),
            "alpha" => Ok(Self::Alpha),
            _ => Err(format!("Invalid Channel: {s}")),
        }
    }
}

impl Channel {
    /// Whether `details`, fetched with this channel's account, offer this channel.
    ///
    /// Beta and alpha builds are only served to accounts enrolled in the app's
    /// testing program.
    #[must_use]
    pub fn is_available_in(self, details: &DetailsResponse) -> bool {
        match self {
            Self::Stable => true,
            Self::Beta | Self::Alpha => is_enrolled_in_testing(details),
        }
    }
}

/// Whether the account that fetched `details` is enrolled in the app's testing
/// program, as Google Play reports in them.
#[must_use]
pub fn is_enrolled_in_testing(details: &DetailsResponse) -> bool {
    details
        .item
        .as_ref()
        .and_then(|item| item.details.as_ref())
        .and_then(|details| details.app_details.as_ref())
        .and_then(|app_details| app_details.testing_program_info.as_ref())
        .and_then(|info| info.subscribed)
        .unwrap_or(false)
}

/// Google Play's availability restriction for an app any account may get.
const UNRESTRICTED: i32 = 1;

/// Google Play's availability restriction for an app made for another kind
/// of device, such as an Android TV app looked up with a phone.
pub const INCOMPATIBLE_DEVICE: i32 = 9;

/// The availability restriction Google Play reports in `details` for the
/// account that fetched them, or `None` when the app is not restricted.
///
/// A restricted app is still listed, but its purchase fails (HTTP 400
/// `DF-DFERH-01` for code 31), so checking first saves those calls.
#[must_use]
pub fn availability_restriction(details: &DetailsResponse) -> Option<i32> {
    details
        .item
        .as_ref()
        .and_then(|item| item.availability.as_ref())
        .and_then(|availability| availability.restriction)
        .filter(|&restriction| restriction != UNRESTRICTED)
}

#[derive(Clone)]
pub struct GooglePlayClient {
    client: Gpapi,
}

impl GooglePlayClient {
    /// Create a client, optionally overriding the advertised ABIs.
    ///
    /// # Errors
    ///
    /// Returns an internal error if the underlying `Gpapi` client cannot be
    /// created for `device_name` (the device database is embedded, so this
    /// means a bad `DEVICE_NAME` or a bug).
    pub fn new_for_abis(
        device_name: &str,
        supported_abis: &[String],
        email: &str,
        aas_token: &str,
    ) -> Result<Self, ApiError> {
        let mut client = Gpapi::new(device_name, email).map_err(|e| {
            console_error!("Failed to create client for device {device_name}: {e}");
            ApiError::misconfigured()
        })?;
        if !supported_abis.is_empty() {
            client.set_supported_abis(supported_abis.iter().cloned());
        }
        client.set_aas_token(aas_token);

        Ok(Self { client })
    }

    /// Log in to Google Play.
    ///
    /// # Errors
    ///
    /// Returns the upstream error if login fails.
    pub async fn initialize(&mut self) -> Result<(), UpstreamError> {
        self.client.login().await
    }

    /// Renew the session of the registered device, or log in when there is
    /// none; see `Gpapi::reauthenticate`.
    ///
    /// # Errors
    ///
    /// Returns the upstream error if login fails.
    pub async fn reauthenticate(&mut self) -> Result<(), UpstreamError> {
        self.client.reauthenticate().await
    }

    #[must_use]
    pub const fn has_registered_device(&self) -> bool {
        self.client.has_registered_device()
    }

    #[must_use]
    pub fn session_state(&self) -> Option<SessionState> {
        self.client.session_state()
    }

    pub fn restore_session(&mut self, state: SessionState) {
        self.client.restore_session(state);
    }

    /// Fetch app details and fast-follow asset packs, of `version_code` when
    /// given; `None` when Google Play does not know the app.
    ///
    /// # Errors
    ///
    /// Returns the upstream error if the API request fails.
    pub async fn get_listing(
        &self,
        package_name: &str,
        version_code: Option<i64>,
    ) -> Result<Option<AppListing>, UpstreamError> {
        match self.client.listing(package_name, version_code).await {
            // The details endpoint answers 404 for unknown packages; before
            // gpapi reported HTTP errors that surfaced as an empty payload.
            Err(e) if gpapi::error::http_status(&*e) == Some(404) => Ok(None),
            other => other,
        }
    }

    /// The version code on the app's production track, asked without the
    /// account so its testing programs do not change it; `None` when Google
    /// Play lists no version.
    ///
    /// # Errors
    ///
    /// Returns the upstream error if the API request fails.
    pub async fn get_production_version_code(
        &self,
        package_name: &str,
    ) -> Result<Option<i64>, UpstreamError> {
        self.client.production_version_code(package_name).await
    }

    /// Fetch download info, with the named asset packs.
    ///
    /// The asset packs take one more upstream call, made only when there are
    /// names to ask for.
    ///
    /// # Errors
    ///
    /// Returns the upstream error if an API request fails.
    pub async fn get_download_info(
        &self,
        package_name: &str,
        version_code: i64,
        asset_packs: &[String],
    ) -> Result<DownloadInfo, UpstreamError> {
        // Boxed: the download future is ~90kB, too large to hold inline.
        let mut info = Box::pin(
            self.client
                .get_download_info(package_name, Some(version_code)),
        )
        .await?;
        if !asset_packs.is_empty() {
            info.asset_packs = self
                .client
                .get_asset_packs(package_name, version_code, asset_packs)
                .await?;
        }
        Ok(info)
    }
}

#[cfg(test)]
#[path = "tests/google_play_client.rs"]
mod tests;
