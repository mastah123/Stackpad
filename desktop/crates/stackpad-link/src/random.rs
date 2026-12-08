//! Random values for ids and pairing codes.

use crate::token::PairingToken;

pub fn bytes<const N: usize>() -> [u8; N] {
    let mut buffer = [0u8; N];
    getrandom::getrandom(&mut buffer).expect("the system has no random source");
    buffer
}

/// A fresh pairing code valid from `now`.
pub fn pairing_token(now: i64) -> PairingToken {
    PairingToken::new(bytes::<16>(), now)
}

/// A new device id: 32 hex characters.
pub fn device_id() -> String {
    bytes::<16>()
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect()
}
