//! How the client registry finds the listing a lookup downloads.

use super::ClientRegistry;
use crate::api_error::{ApiError, Stage};
use crate::download_merge::{DOWNLOAD_TARGETS, TV_DEVICE, TV_DOWNLOAD_TARGETS, Target};
use crate::google_play_client::{
    Channel, INCOMPATIBLE_DEVICE, availability_restriction, is_enrolled_in_testing,
};
use crate::release::Release;
use gpapi::AppListing;

impl ClientRegistry {
    /// Details of `package_name` as `device_name` sees them, of `version_code`
    /// when given; `None` when Google Play does not know the app.
    async fn get_listing(
        &self,
        channel: Channel,
        device_name: &str,
        package_name: &str,
        version_code: Option<i64>,
    ) -> Result<Option<AppListing>, ApiError> {
        self.with_session(
            channel,
            device_name,
            &[],
            Stage::Details,
            |client| async move { client.get_listing(package_name, version_code).await },
        )
        .await
    }

    /// Details of `package_name` and the targets to download it with.
    ///
    /// Apps made for TVs are listed for a phone but restricted to TVs, so
    /// they are looked up again as a TV, and downloaded as one.
    async fn get_compatible_listing(
        &self,
        release: Release,
        device_name: &str,
        package_name: &str,
    ) -> Result<(AppListing, &'static [Target]), ApiError> {
        let channel = release.channel();
        let version_code = release.version_code();
        let phone_listing = self
            .get_listing(channel, device_name, package_name, version_code)
            .await?
            .ok_or_else(|| ApiError::not_found(package_name))?;
        if availability_restriction(&phone_listing.details) != Some(INCOMPATIBLE_DEVICE) {
            return Ok((phone_listing, &DOWNLOAD_TARGETS));
        }
        match self
            .get_listing(channel, TV_DEVICE, package_name, version_code)
            .await?
        {
            Some(tv_listing) if availability_restriction(&tv_listing.details).is_none() => {
                Ok((tv_listing, &TV_DOWNLOAD_TARGETS))
            }
            _ => Ok((phone_listing, &DOWNLOAD_TARGETS)),
        }
    }

    /// The listing for `release`, and the release it describes.
    ///
    /// Google Play serves an account enrolled in an app's testing program the
    /// testing build, also on the stable channel. Such a stable lookup is
    /// pinned to the production version code, which Google Play reports to
    /// requests without an account, so it costs two more upstream calls.
    pub(super) async fn get_release_listing(
        &self,
        release: Release,
        device_name: &str,
        package_name: &str,
    ) -> Result<(AppListing, &'static [Target], Release), ApiError> {
        // Boxed: the listings are too large to hold inline.
        let (listing, targets) =
            Box::pin(self.get_compatible_listing(release, device_name, package_name)).await?;
        if release != Release::Latest(Channel::Stable) || !is_enrolled_in_testing(&listing.details)
        {
            return Ok((listing, targets, release));
        }
        // shortcut: asked as the phone profile, so a TV-only app reports no version and is
        // unavailable on stable; ask as the TV profile too if such an app comes up.
        let production = self
            .with_session(
                Channel::Stable,
                device_name,
                &[],
                Stage::Details,
                |client| async move { client.get_production_version_code(package_name).await },
            )
            .await?
            .ok_or_else(|| ApiError::channel_unavailable(Channel::Stable, package_name))?;
        let pinned = Release::Version(production);
        let (listing, targets) =
            Box::pin(self.get_compatible_listing(pinned, device_name, package_name)).await?;
        Ok((listing, targets, pinned))
    }
}
