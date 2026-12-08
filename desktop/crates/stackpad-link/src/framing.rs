//! Length-prefixed messages over any byte stream: 4 bytes (big endian) of length, then the bytes.

use std::io::{self, Read, Write};

/// The largest message accepted (a picture or recording is sent as one message).
pub const MAX_FRAME: usize = 64 * 1024 * 1024;

pub fn write_frame<W: Write>(writer: &mut W, bytes: &[u8]) -> io::Result<()> {
    if bytes.len() > MAX_FRAME {
        return Err(io::Error::new(
            io::ErrorKind::InvalidInput,
            "message too large",
        ));
    }
    writer.write_all(&(bytes.len() as u32).to_be_bytes())?;
    writer.write_all(bytes)
}

pub fn read_frame<R: Read>(reader: &mut R) -> io::Result<Vec<u8>> {
    let mut length = [0u8; 4];
    reader.read_exact(&mut length)?;
    let length = u32::from_be_bytes(length) as usize;
    if length > MAX_FRAME {
        return Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "message too large",
        ));
    }
    let mut bytes = vec![0u8; length];
    reader.read_exact(&mut bytes)?;
    Ok(bytes)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Cursor;

    #[test]
    fn frames_round_trip_in_order() {
        let mut buffer = Vec::new();
        write_frame(&mut buffer, b"one").unwrap();
        write_frame(&mut buffer, b"").unwrap();
        write_frame(&mut buffer, b"three").unwrap();
        let mut reader = Cursor::new(buffer);
        assert_eq!(read_frame(&mut reader).unwrap(), b"one");
        assert_eq!(read_frame(&mut reader).unwrap(), b"");
        assert_eq!(read_frame(&mut reader).unwrap(), b"three");
        assert!(read_frame(&mut reader).is_err());
    }

    #[test]
    fn a_huge_announced_length_is_refused_without_allocating() {
        let mut reader = Cursor::new(u32::MAX.to_be_bytes().to_vec());
        let error = read_frame(&mut reader).unwrap_err();
        assert_eq!(error.kind(), io::ErrorKind::InvalidData);
    }

    #[test]
    fn a_cut_off_message_is_an_error() {
        let mut buffer = Vec::new();
        write_frame(&mut buffer, b"hello").unwrap();
        buffer.truncate(6);
        assert!(read_frame(&mut Cursor::new(buffer)).is_err());
    }
}
