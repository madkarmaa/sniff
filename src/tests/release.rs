use super::*;

#[test]
fn releases_are_channels_or_version_codes() {
    assert_eq!("Beta".parse(), Ok(Release::Latest(Channel::Beta)));
    assert_eq!("359020".parse(), Ok(Release::Version(359_020)));
    assert_eq!(Release::Version(359_020).channel(), Channel::Stable);
    assert_eq!(Release::Latest(Channel::Alpha).version_code(), None);
    for invalid in ["0", "2147483648", "", "+1", "-1", "snapshot"] {
        assert!(invalid.parse::<Release>().is_err(), "{invalid}");
    }
}
