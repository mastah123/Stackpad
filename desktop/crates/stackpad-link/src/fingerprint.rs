//! A certificate's fingerprint: SHA-256 of its DER bytes, as 64 lowercase hex characters.

use sha2::{Digest, Sha256};

pub fn of_der(der: &[u8]) -> String {
    Sha256::digest(der)
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect()
}

/// The 32 bytes behind a fingerprint text, or `None` if it is not one.
pub fn parse(text: &str) -> Option<[u8; 32]> {
    if text.len() != 64 || !text.is_ascii() {
        return None;
    }
    let mut bytes = [0u8; 32];
    for (index, byte) in bytes.iter_mut().enumerate() {
        *byte = u8::from_str_radix(&text[index * 2..index * 2 + 2], 16).ok()?;
    }
    Some(bytes)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn known_hash() {
        assert_eq!(
            of_der(b"abc"),
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        );
    }

    #[test]
    fn parse_round_trips_and_rejects_junk() {
        let text = of_der(b"x");
        let bytes = parse(&text).unwrap();
        assert_eq!(
            bytes.iter().map(|b| format!("{b:02x}")).collect::<String>(),
            text
        );
        assert!(parse("abc").is_none());
        assert!(parse(&"zz".repeat(32)).is_none());
    }
}
