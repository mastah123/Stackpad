//! Text offsets. The phone counts text in UTF-16 code units (Kotlin and Java strings), so the spans
//! stored in a note are UTF-16 offsets. Rust strings are UTF-8; these helpers convert between the two.

/// Length of `text` in UTF-16 code units.
pub fn len(text: &str) -> usize {
    text.chars().map(char::len_utf16).sum()
}

/// The UTF-8 byte index of the character at UTF-16 offset `offset`, or `None` when the offset is past
/// the end or falls in the middle of a surrogate pair. An offset equal to the length gives `text.len()`.
pub fn byte_index(text: &str, offset: usize) -> Option<usize> {
    let mut units = 0;
    for (index, ch) in text.char_indices() {
        if units == offset {
            return Some(index);
        }
        units += ch.len_utf16();
        if units > offset {
            return None;
        }
    }
    (units == offset).then_some(text.len())
}

/// The UTF-16 offset of the UTF-8 byte index `index` (which must be on a character boundary).
pub fn offset_of(text: &str, index: usize) -> Option<usize> {
    text.get(..index).map(len)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn ascii_offsets_match_bytes() {
        assert_eq!(len("hello"), 5);
        assert_eq!(byte_index("hello", 2), Some(2));
        assert_eq!(byte_index("hello", 5), Some(5));
        assert_eq!(byte_index("hello", 6), None);
    }

    #[test]
    fn emoji_counts_as_two_units() {
        let text = "a😀b";
        assert_eq!(len(text), 4);
        assert_eq!(byte_index(text, 1), Some(1));
        assert_eq!(byte_index(text, 3), Some(5));
        assert_eq!(byte_index(text, 4), Some(6));
    }

    #[test]
    fn offset_inside_a_surrogate_pair_is_rejected() {
        assert_eq!(byte_index("a😀b", 2), None);
    }

    #[test]
    fn accents_and_japanese_are_one_unit_but_several_bytes() {
        let text = "é日";
        assert_eq!(len(text), 2);
        assert_eq!(byte_index(text, 1), Some(2));
        assert_eq!(byte_index(text, 2), Some(5));
    }

    #[test]
    fn offset_of_is_the_inverse_of_byte_index() {
        let text = "a😀b日";
        for offset in [0, 1, 3, 4, 5] {
            let index = byte_index(text, offset).unwrap();
            assert_eq!(offset_of(text, index), Some(offset));
        }
        assert_eq!(offset_of(text, 2), None);
    }
}
