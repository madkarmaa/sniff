use crate::Gpapi;
use crate::error::{Error as GpapiError, ErrorKind as GpapiErrorKind};
use googleplay_protobuf::{BulkDetailsRequest, BulkDetailsResponse};
use prost::Message;
use std::collections::HashMap;
use std::error::Error;

impl Gpapi {
    /// Play Store bulk detail request for multiple apps.
    ///
    /// # Arguments
    ///
    /// * `pkg_names` - An array of string types specifying package app IDs
    ///
    /// # Errors
    ///
    /// Returns an error if login is required or if the bulk-details request
    /// fails.
    pub async fn bulk_details(
        &self,
        pkg_names: &[&str],
    ) -> Result<Option<BulkDetailsResponse>, Box<dyn Error + Send + Sync>> {
        if self.auth_token.is_none() {
            return Err(Box::new(GpapiError::new(GpapiErrorKind::LoginRequired)));
        }
        self.request_bulk_details(pkg_names, self.get_default_headers()?)
            .await
    }

    /// The version code Google Play offers on the production track to
    /// devices like this one, asked without the account, so the account's
    /// enrollment in a testing program does not change it. `None` when
    /// Google Play lists no version for the package.
    ///
    /// # Errors
    ///
    /// Returns an error if the request fails or the response cannot be
    /// decoded.
    pub async fn production_version_code(
        &self,
        pkg_name: &str,
    ) -> Result<Option<i64>, Box<dyn Error + Send + Sync>> {
        // Unlike `details`, `bulkDetails` also answers without an account.
        let mut headers = self.get_default_headers()?;
        headers.remove("Authorization");
        let response = self.request_bulk_details(&[pkg_name], headers).await?;
        Ok(response.and_then(first_version_code))
    }

    async fn request_bulk_details(
        &self,
        pkg_names: &[&str],
        headers: HashMap<&str, String>,
    ) -> Result<Option<BulkDetailsResponse>, Box<dyn Error + Send + Sync>> {
        let req = BulkDetailsRequest {
            doc_id: pkg_names.iter().copied().map(String::from).collect(),
            include_child_docs: Some(false),
            ..Default::default()
        };
        let resp = self
            .execute_request("bulkDetails", None, Some(&req.encode_to_vec()), headers)
            .await?;
        Ok(resp
            .payload
            .and_then(|payload| payload.bulk_details_response))
    }
}

/// The version code of the first app in `response`, or `None` when it lists
/// none; an unknown package comes back as an entry without an item.
fn first_version_code(response: BulkDetailsResponse) -> Option<i64> {
    response
        .entry
        .into_iter()
        .next()?
        .item?
        .details?
        .app_details?
        .version_code
}

#[cfg(test)]
#[path = "tests/bulk_details.rs"]
mod tests;
