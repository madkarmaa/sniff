use crate::google_play_client::Channel;
use std::str::FromStr;

/// What a lookup asks for: the latest version on a channel, or one version
/// by its code. Versions are looked up with the stable channel's account.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Release {
    Latest(Channel),
    Version(i64),
}

impl Release {
    /// The channel whose account looks the release up.
    #[must_use]
    pub const fn channel(self) -> Channel {
        match self {
            Self::Latest(channel) => channel,
            Self::Version(_) => Channel::Stable,
        }
    }

    #[must_use]
    pub const fn version_code(self) -> Option<i64> {
        match self {
            Self::Latest(_) => None,
            Self::Version(version_code) => Some(version_code),
        }
    }
}

impl std::fmt::Display for Release {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::Latest(channel) => channel.fmt(f),
            Self::Version(version_code) => version_code.fmt(f),
        }
    }
}

impl FromStr for Release {
    type Err = String;

    /// Parse a channel name (case-insensitive) or a version code, which
    /// Android keeps between 1 and `i32::MAX`.
    fn from_str(s: &str) -> Result<Self, Self::Err> {
        if s.is_empty() || !s.bytes().all(|byte| byte.is_ascii_digit()) {
            return Channel::from_str(s).map(Self::Latest);
        }
        match s.parse::<i32>() {
            Ok(version_code) if version_code > 0 => Ok(Self::Version(i64::from(version_code))),
            _ => Err(format!("Invalid version code: {s}")),
        }
    }
}

#[cfg(test)]
#[path = "tests/release.rs"]
mod tests;
