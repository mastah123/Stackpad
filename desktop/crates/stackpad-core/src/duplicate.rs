//! Making a copy of a note with fresh ids.

use crate::block::Block;
use crate::note::Note;

impl Block {
    pub fn set_id(&mut self, id: String) {
        match self {
            Block::Text(b) => b.id = id,
            Block::List(b) => b.id = id,
            Block::Checklist(b) => b.id = id,
            Block::Image(b) => b.id = id,
            Block::Sheet(b) => b.id = id,
            Block::Audio(b) => b.id = id,
            Block::Link(b) => b.id = id,
            Block::Prompt(b) => b.id = id,
            Block::Quote(b) => b.id = id,
            Block::Code(b) => b.id = id,
            Block::Divider(b) => b.id = id,
        }
    }
}

impl Note {
    /// A copy with a new id and new block and item ids. It is not pinned, archived, trashed or
    /// locked, and starts now. Pictures and recordings are shared with the original (same files).
    pub fn duplicate(
        &self,
        new_id: String,
        new_item_id: &mut dyn FnMut() -> String,
        now: i64,
    ) -> Note {
        let mut copy = self.clone();
        copy.id = new_id;
        if !copy.title.trim().is_empty() {
            copy.title = format!("{} (copy)", copy.title.trim_end());
        }
        copy.pinned = false;
        copy.archived = false;
        copy.trashed_at = None;
        copy.locked = false;
        copy.created_at = now;
        copy.updated_at = now;
        for block in &mut copy.blocks {
            block.set_id(new_item_id());
            match block {
                Block::List(b) => b.items.iter_mut().for_each(|i| i.id = new_item_id()),
                Block::Checklist(b) => b.items.iter_mut().for_each(|i| i.id = new_item_id()),
                _ => {}
            }
        }
        copy
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::block::{ListBlock, ListItem, ListKind};

    #[test]
    fn the_copy_has_new_ids_and_a_plain_state() {
        let note = Note {
            id: "old".into(),
            title: "Plan".into(),
            blocks: vec![Block::List(ListBlock {
                id: "b".into(),
                kind: ListKind::Bullet,
                items: vec![ListItem {
                    id: "i".into(),
                    text: "x".into(),
                    checked: false,
                    indent: 0,
                    spans: Vec::new(),
                }],
            })],
            pinned: true,
            created_at: 1,
            updated_at: 2,
            folder_id: Some("f".into()),
            tags: vec!["t".into()],
            color: 3,
            trashed_at: None,
            locked: false,
            archived: true,
        };
        let mut n = 0;
        let copy = note.duplicate(
            "new".into(),
            &mut || {
                n += 1;
                format!("id{n}")
            },
            9,
        );
        assert_eq!(copy.id, "new");
        assert_eq!(copy.title, "Plan (copy)");
        assert!(!copy.pinned && !copy.archived);
        assert_eq!((copy.created_at, copy.updated_at), (9, 9));
        assert_eq!(
            (copy.folder_id.as_deref(), copy.color, copy.tags.len()),
            (Some("f"), 3, 1)
        );
        assert_eq!(copy.blocks[0].id(), "id1");
        let Block::List(list) = &copy.blocks[0] else {
            panic!()
        };
        assert_eq!(list.items[0].id, "id2");
    }
}
