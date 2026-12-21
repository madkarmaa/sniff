//! The `getItems` messages `items` sends and reads, cut down to the fields
//! Google Play needs for an app's version. They follow Aurora Store's
//! gplayapi (<https://gitlab.com/AuroraOSS/gplayapi>, GPL-3.0-or-later).

use prost::Message;

#[derive(Clone, PartialEq, Eq, Message)]
pub struct ItemRequest {
    #[prost(message, repeated, tag = "2")]
    pub items: Vec<ItemRequestEntry>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct ItemRequestEntry {
    #[prost(message, optional, tag = "1")]
    pub info: Option<ItemRequestInfo>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct ItemRequestInfo {
    #[prost(message, optional, tag = "1")]
    pub identifier: Option<ItemIdentifier>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct ItemIdentifier {
    #[prost(string, optional, tag = "1")]
    pub id: Option<String>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct ItemResponse {
    #[prost(message, optional, tag = "11")]
    pub item: Option<ResponseItem>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct ResponseItem {
    #[prost(message, optional, tag = "2")]
    pub metadata: Option<ItemMetadata>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct ItemMetadata {
    #[prost(message, optional, tag = "3")]
    pub generic: Option<GenericMetadata>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct GenericMetadata {
    #[prost(message, optional, tag = "2")]
    pub version_info: Option<VersionInfo>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct VersionInfo {
    #[prost(int64, optional, tag = "1")]
    pub version_code: Option<i64>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct RequestHeader {
    #[prost(message, optional, tag = "20")]
    pub device_meta: Option<DeviceMeta>,
    #[prost(message, optional, tag = "21")]
    pub user_agent: Option<UserAgent>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct DeviceMeta {
    #[prost(message, optional, tag = "1")]
    pub android: Option<AndroidVersionMeta>,
    /// Always empty, but Google Play's own client sends it.
    #[prost(message, optional, tag = "2")]
    pub unknown1: Option<EmptyMessage>,
    #[prost(uint32, optional, tag = "3")]
    pub unknown2: Option<u32>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct EmptyMessage {}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct AndroidVersionMeta {
    #[prost(uint32, optional, tag = "1")]
    pub android_sdk: Option<u32>,
    #[prost(string, optional, tag = "2")]
    pub build_number: Option<String>,
    #[prost(string, optional, tag = "3")]
    pub android_version: Option<String>,
    /// The Play Store's version code.
    #[prost(uint64, optional, tag = "4")]
    pub vending_version: Option<u64>,
}

#[derive(Clone, PartialEq, Eq, Message)]
pub struct UserAgent {
    #[prost(string, optional, tag = "1")]
    pub device_name: Option<String>,
    #[prost(string, optional, tag = "2")]
    pub device_hardware: Option<String>,
    #[prost(string, optional, tag = "3")]
    pub device_model_name: Option<String>,
    #[prost(string, optional, tag = "4")]
    pub finsky_version: Option<String>,
    #[prost(string, optional, tag = "5")]
    pub device_product_name: Option<String>,
    #[prost(uint64, optional, tag = "6")]
    pub android_id: Option<u64>,
    #[prost(string, optional, tag = "7")]
    pub build_fingerprint: Option<String>,
}
