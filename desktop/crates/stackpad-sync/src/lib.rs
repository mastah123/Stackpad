//! Stackpad sync rules. No networking here: this crate decides what two devices should do and
//! defines the messages they exchange, so the rules can be tested without a phone.

pub mod clock;
pub mod message;
pub mod plan;
