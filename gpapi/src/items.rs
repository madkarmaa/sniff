//! The production version of an app, from the `getItems` endpoint of the
//! Play Store's newer API. Asked without an account, it describes the app as
//! Google Play offers it to everyone, so an account enrolled in the app's
//! testing program can still learn the version on the production track.
//!
//! The signed `X-PS-RH` header follows Aurora Store's gplayapi
//! (<https://gitlab.com/AuroraOSS/gplayapi>, GPL-3.0-or-later), cut down to
//! what Google Play requires for the version.

use crate::Gpapi;
use crate::error::{Error as GpapiError, ErrorKind as GpapiErrorKind};
use crate::headers::invalid_response;
use crate::items_messages::{
    AndroidVersionMeta, DeviceMeta, EmptyMessage, ItemIdentifier, ItemRequest, ItemRequestEntry,
    ItemRequestInfo, ItemResponse, RequestHeader, UserAgent,
};
use crate::transport::{http_error, is_success_status};
use flate2::Compression;
use flate2::write::GzEncoder;
use prost::Message;
use std::error::Error;
use std::io::Write;

const GET_ITEMS_URL: &str = "https://play.googleapis.com/fdfe/getItems";

/// A `FieldMask` asking for `GenericMetadata.version_info` (field 2) only, as
/// unpadded standard Base64: field 4 holds the bitset `0x04`.
const VERSION_FIELD_MASK: &str = "IgEE";

impl Gpapi {
    /// The version code Google Play offers on the production track to
    /// devices like this one, asked without the account, so the account's
    /// enrollment in a testing program does not change it. `None` when
    /// Google Play lists no version for the package.
    ///
    /// # Errors
    ///
    /// Returns an error if the device is not registered yet, the request
    /// fails or the response cannot be decoded.
    pub async fn production_version_code(
        &self,
        pkg_name: &str,
    ) -> Result<Option<i64>, Box<dyn Error + Send + Sync>> {
        let request = ItemRequest {
            items: vec![ItemRequestEntry {
                info: Some(ItemRequestInfo {
                    identifier: Some(ItemIdentifier {
                        id: Some(pkg_name.to_string()),
                    }),
                }),
            }],
        };
        let build = self.build()?;
        let sdk = build.sdk_version.ok_or_else(invalid_response)?;
        let model = build.model.as_deref().ok_or_else(invalid_response)?;
        let build_id = self.extra_info("Build.ID")?;
        // Build.BRAND, which the device profiles keep in the carrier field.
        let brand = build.carrier.as_deref().unwrap_or_default();
        let response = self
            .client
            .post(GET_ITEMS_URL)
            .header(
                "user-agent",
                format!("Dalvik/2.1.0 (Linux; U; Android {sdk}; {brand} {model} Build/{build_id})"),
            )
            .header("accept-language", self.locale.replace('_', "-"))
            .header("x-ps-rh", self.signed_request_header()?)
            .header("x-dfe-item-field-mask", VERSION_FIELD_MASK)
            .header("content-type", "application/x-protobuf")
            .body(request.encode_to_vec())
            .send()
            .await?;
        let status = response.status().as_u16();
        let body = response.bytes().await?;
        if !is_success_status(status) {
            return Err(http_error(status, &body));
        }
        Ok(production_version_code_in(&body)?)
    }

    /// The `X-PS-RH` header: the device's identity as a gzipped, unpadded
    /// URL-safe Base64 `RequestHeader`.
    fn signed_request_header(&self) -> Result<String, Box<dyn Error + Send + Sync>> {
        let gsf_id = self
            .gsf_id
            .ok_or_else(|| GpapiError::new(GpapiErrorKind::LoginRequired))?;
        let build = self.build()?;
        let header = RequestHeader {
            device_meta: Some(DeviceMeta {
                android: Some(AndroidVersionMeta {
                    android_sdk: build.sdk_version.and_then(|sdk| u32::try_from(sdk).ok()),
                    build_number: Some(self.extra_info("Build.ID")?.to_string()),
                    android_version: Some(self.extra_info("Build.VERSION.RELEASE")?.to_string()),
                    vending_version: self.extra_info("Vending.version")?.parse().ok(),
                }),
                unknown1: Some(EmptyMessage {}),
                unknown2: Some(1),
            }),
            user_agent: Some(UserAgent {
                device_name: build.device.clone(),
                device_hardware: build.product.clone(),
                device_model_name: build.model.clone(),
                finsky_version: Some(format!(
                    "Finsky/{}",
                    self.extra_info("Vending.versionString")?
                )),
                device_product_name: build.build_product.clone(),
                // The same 64 bits, read as unsigned the way Android does.
                android_id: Some(gsf_id.cast_unsigned()),
                build_fingerprint: build.id.clone(),
            }),
        };
        let mut gzip = GzEncoder::new(Vec::new(), Compression::default());
        gzip.write_all(&header.encode_to_vec())?;
        Ok(base64_url_unpadded(&gzip.finish()?))
    }
}

/// The version code in a `getItems` response, or `None` when it lists none.
fn production_version_code_in(body: &[u8]) -> Result<Option<i64>, prost::DecodeError> {
    Ok(ItemResponse::decode(body)?
        .item
        .and_then(|item| item.metadata)
        .and_then(|metadata| metadata.generic)
        .and_then(|generic| generic.version_info)
        .and_then(|version_info| version_info.version_code))
}

fn base64_url_unpadded(bytes: &[u8]) -> String {
    const ALPHABET: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    let mut encoded = String::new();
    for chunk in bytes.chunks(3) {
        // The chunk in the low three bytes, so its 24 bits are four sextets.
        let mut word = [0u8; 4];
        for (slot, &byte) in word.iter_mut().skip(1).zip(chunk) {
            *slot = byte;
        }
        let bits = u32::from_be_bytes(word);
        // A chunk of n bytes fills n + 1 characters; the rest would be padding.
        for shift in [18, 12, 6, 0]
            .into_iter()
            .take(chunk.len().saturating_add(1))
        {
            let sextet = bits.checked_shr(shift).unwrap_or_default() & 0x3F;
            let letter = usize::try_from(sextet)
                .ok()
                .and_then(|index| ALPHABET.get(index));
            encoded.extend(letter.map(|&letter| char::from(letter)));
        }
    }
    encoded
}

#[cfg(test)]
#[path = "tests/items.rs"]
mod tests;
