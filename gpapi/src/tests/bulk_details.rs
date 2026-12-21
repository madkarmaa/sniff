use super::*;
use googleplay_protobuf::{AppDetails, BulkDetailsEntry, DocumentDetails, Item};

fn bulk_response(item: Option<Item>) -> BulkDetailsResponse {
    BulkDetailsResponse {
        entry: vec![BulkDetailsEntry { item }],
    }
}

#[test]
fn reads_the_production_version_code() {
    let item = Item {
        details: Some(DocumentDetails {
            app_details: Some(AppDetails {
                version_code: Some(359_020),
                ..Default::default()
            }),
            ..Default::default()
        }),
        ..Default::default()
    };
    assert_eq!(first_version_code(bulk_response(Some(item))), Some(359_020));
}

#[test]
fn an_unknown_package_has_no_production_version() {
    assert_eq!(first_version_code(bulk_response(None)), None);
    assert_eq!(first_version_code(BulkDetailsResponse::default()), None);
}
