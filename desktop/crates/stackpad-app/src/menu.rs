//! The note menu on the right, the folder controls and undo/redo: wiring between the window and
//! the store.

use std::cell::RefCell;
use std::path::{Path, PathBuf};
use std::rc::Rc;

use slint::{ComponentHandle, ModelRc, SharedString, VecModel};
use stackpad_core::export;
use stackpad_core::{Note, NoteVersion};
use stackpad_link::random::device_id as new_id;

use crate::workspace::locked;
use crate::{AppWindow, Ctx, HistoryRow, format, now_ms};

/// Where exported files are written, inside the data folder.
pub fn exports_dir(data: &Path) -> PathBuf {
    data.join("exports")
}

/// `name.ext`, or `name (2).ext`, `name (3).ext` when the file already exists.
pub fn free_path(dir: &Path, stem: &str, ext: &str) -> PathBuf {
    let first = dir.join(format!("{stem}.{ext}"));
    if !first.exists() {
        return first;
    }
    (2..)
        .map(|n| dir.join(format!("{stem} ({n}).{ext}")))
        .find(|path| !path.exists())
        .unwrap_or(first)
}

fn clipboard_set(text: String) -> bool {
    arboard::Clipboard::new()
        .and_then(|mut clipboard| clipboard.set_text(text))
        .is_ok()
}

/// A copy of the open note, saved so that the pending edits are included.
fn open_note(ctx: &Ctx) -> Option<Note> {
    ctx.ws.borrow_mut().flush(now_ms());
    ctx.ws.borrow().note().filter(|n| !n.locked).cloned()
}

pub fn install(ui: &AppWindow, ctx: &Ctx, data: PathBuf) {
    // --- copy and export ---
    ui.on_copy_note({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            let Some(note) = open_note(&ctx) else { return };
            let done = clipboard_set(export::markdown(&note));
            ui.set_status(
                if done {
                    "Note copied as Markdown."
                } else {
                    "Could not copy to the clipboard."
                }
                .into(),
            );
        }
    });
    ui.on_export_note({
        let (weak, ctx, data) = (ui.as_weak(), ctx.clone(), data.clone());
        move |markdown| {
            let Some(ui) = weak.upgrade() else { return };
            let Some(note) = open_note(&ctx) else { return };
            let dir = exports_dir(&data);
            let (text, ext) = if markdown {
                (export::markdown(&note), "md")
            } else {
                (export::plain_text(&note), "txt")
            };
            let path = free_path(&dir, &export::file_stem(&note), ext);
            let saved = std::fs::create_dir_all(&dir).and_then(|_| std::fs::write(&path, text));
            ui.set_status(
                match saved {
                    Ok(()) => format!("Saved {}", path.display()),
                    Err(_) => "Could not save the file.".to_string(),
                }
                .into(),
            );
        }
    });

    // --- duplicate and color ---
    ui.on_duplicate_note({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            let Some(note) = open_note(&ctx) else { return };
            let now = now_ms();
            let copy = note.duplicate(new_id(), &mut new_id, now);
            if locked(&ctx.store).save_note(&copy, now).is_err() {
                ui.set_status("Could not duplicate the note.".into());
                return;
            }
            ctx.ws.borrow_mut().open(&copy.id, now);
            ctx.refresh_notes(&ui);
            ctx.show_note(&ui);
            ui.set_status("Note duplicated. You are editing the copy.".into());
        }
    });
    ui.on_set_color({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |color| {
            if let Some(ui) = weak.upgrade() {
                ctx.organize(&ui, move |store, id, now| store.set_color(id, color, now));
            }
        }
    });

    // --- history ---
    let versions: Rc<RefCell<Vec<NoteVersion>>> = Rc::new(RefCell::new(Vec::new()));
    ui.on_open_history({
        let (weak, ctx, versions) = (ui.as_weak(), ctx.clone(), versions.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            let Some(note) = open_note(&ctx) else { return };
            let list = locked(&ctx.store).versions(&note.id).unwrap_or_default();
            let rows: Vec<HistoryRow> = list
                .iter()
                .enumerate()
                .map(|(index, v)| HistoryRow {
                    index: index as i32,
                    date: format::date_time(v.saved_at).into(),
                    summary: if v.title.trim().is_empty() {
                        export::blocks_preview(&v.blocks)
                    } else {
                        v.title.trim().to_string()
                    }
                    .into(),
                })
                .collect();
            *versions.borrow_mut() = list;
            ui.set_history_rows(ModelRc::new(VecModel::from(rows)));
            ui.set_history_open(true);
        }
    });
    ui.on_restore_version({
        let (weak, ctx, versions) = (ui.as_weak(), ctx.clone(), versions.clone());
        move |index| {
            let Some(ui) = weak.upgrade() else { return };
            let Some(version) = versions.borrow().get(index as usize).cloned() else {
                return;
            };
            let Some(note) = open_note(&ctx) else { return };
            let now = now_ms();
            // Today's text stays in the history, so the restore can be taken back.
            let _ = locked(&ctx.store).keep_version_now(&note.id, now);
            ctx.ws
                .borrow_mut()
                .replace_content(version.title, version.blocks);
            ctx.ws.borrow_mut().flush(now_ms());
            ctx.refresh_notes(&ui);
            ctx.show_note(&ui);
            ui.set_status("Version restored.".into());
        }
    });

    // --- folders ---
    let selected_folder = |ctx: &Ctx, ui: &AppWindow| {
        let index = ui.get_filter_index();
        (index >= 2)
            .then(|| ctx.folders.borrow().get((index - 2) as usize).cloned())
            .flatten()
    };
    ui.on_rename_folder({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |name| {
            let Some(ui) = weak.upgrade() else { return };
            let Some(folder) = selected_folder(&ctx, &ui) else {
                return;
            };
            let renamed = locked(&ctx.store).rename_folder(&folder.id, &name, now_ms());
            match renamed {
                Ok(true) => {
                    ctx.refresh_folders(&ui);
                    // The list is sorted by name, so find the folder again.
                    if let Some(position) =
                        ctx.folders.borrow().iter().position(|f| f.id == folder.id)
                    {
                        ui.set_filter_index(position as i32 + 2);
                        let new_name = ctx.folders.borrow()[position].name.clone();
                        ui.set_folder_rename(new_name.into());
                    }
                    ctx.ws.borrow_mut().reload();
                    ctx.refresh_notes(&ui);
                    ui.set_status("Folder renamed.".into());
                }
                Ok(false) => ui.set_status("Type a name for the folder first.".into()),
                Err(_) => ui.set_status("Could not rename the folder.".into()),
            }
        }
    });
    ui.on_delete_folder({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            let Some(folder) = selected_folder(&ctx, &ui) else {
                return;
            };
            let deleted = locked(&ctx.store).delete_folder(&folder.id, now_ms());
            if deleted.is_err() {
                ui.set_status("Could not delete the folder.".into());
                return;
            }
            ui.set_filter_index(0);
            ui.set_folder_rename(SharedString::new());
            ctx.refresh_folders(&ui);
            ctx.ws.borrow_mut().reload();
            ctx.refresh_notes(&ui);
            ctx.show_note(&ui);
            ui.set_status(
                format!("Folder \"{}\" deleted. Its notes were kept.", folder.name).into(),
            );
        }
    });

    // --- undo and redo ---
    ui.on_undo({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                if ctx.ws.borrow_mut().undo() {
                    ctx.show_note(&ui);
                }
            }
        }
    });
    ui.on_redo({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                if ctx.ws.borrow_mut().redo() {
                    ctx.show_note(&ui);
                }
            }
        }
    });
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn export_names_do_not_overwrite() {
        let dir = std::env::temp_dir().join(format!("stackpad-menu-test-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let first = free_path(&dir, "Note", "md");
        assert_eq!(first, dir.join("Note.md"));
        std::fs::write(&first, "x").unwrap();
        assert_eq!(free_path(&dir, "Note", "md"), dir.join("Note (2).md"));
        std::fs::remove_dir_all(&dir).unwrap();
    }
}
