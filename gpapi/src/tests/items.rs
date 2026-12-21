use super::*;
use crate::items_messages::{GenericMetadata, ItemMetadata, ResponseItem, VersionInfo};
use flate2::read::GzDecoder;
use std::io::Read;

fn response(version_code: Option<i64>) -> Vec<u8> {
    ItemResponse {
        item: Some(ResponseItem {
            metadata: Some(ItemMetadata {
                generic: Some(GenericMetadata {
                    version_info: version_code.map(|version_code| VersionInfo {
                        version_code: Some(version_code),
                    }),
                }),
            }),
        }),
    }
    .encode_to_vec()
}

#[test]
fn reads_the_version_code_from_the_response() -> Result<(), prost::DecodeError> {
    assert_eq!(
        production_version_code_in(&response(Some(359_020)))?,
        Some(359_020)
    );
    assert_eq!(production_version_code_in(&response(None))?, None);
    // An unknown package comes back without an item.
    assert_eq!(production_version_code_in(&[])?, None);
    Ok(())
}

#[test]
fn encodes_url_safe_base64_without_padding() {
    assert_eq!(base64_url_unpadded(b""), "");
    assert_eq!(base64_url_unpadded(b"f"), "Zg");
    assert_eq!(base64_url_unpadded(b"fo"), "Zm8");
    assert_eq!(base64_url_unpadded(b"foo"), "Zm9v");
    assert_eq!(base64_url_unpadded(&[0xFB, 0xFF]), "-_8");
}

#[test]
fn the_field_mask_asks_for_the_version_only() {
    // Field 4, length 1, the bitset with bit 2 set.
    assert_eq!(base64_url_unpadded(&[0x22, 0x01, 0x04]), VERSION_FIELD_MASK);
}

#[test]
fn signs_the_device_into_the_request_header() -> Result<(), Box<dyn Error + Send + Sync>> {
    let mut api = Gpapi::new("px_9a", "user@example.com")?;
    assert!(
        api.signed_request_header().is_err(),
        "needs a registered device"
    );

    api.gsf_id = Some(-1);
    let header = api.signed_request_header()?;
    let gzipped = decode_base64_url(&header);
    let mut encoded = Vec::new();
    GzDecoder::new(&gzipped[..]).read_to_end(&mut encoded)?;
    let user_agent = RequestHeader::decode(&encoded[..])?
        .user_agent
        .ok_or("no user agent")?;
    assert_eq!(user_agent.android_id, Some(u64::MAX));
    assert_eq!(user_agent.device_model_name.as_deref(), Some("Pixel 9a"));
    Ok(())
}

fn decode_base64_url(text: &str) -> Vec<u8> {
    const ALPHABET: &[u8] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    let mut bytes = Vec::new();
    let (mut buffer, mut bits) = (0u32, 0);
    for character in text.bytes() {
        let sextet = ALPHABET.iter().position(|&letter| letter == character);
        buffer = buffer << 6 | u32::try_from(sextet.unwrap_or_default()).unwrap_or_default();
        bits += 6;
        if bits >= 8 {
            bits -= 8;
            bytes.push(u8::try_from(buffer >> bits & 0xFF).unwrap_or_default());
        }
    }
    bytes
}
