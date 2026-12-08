//! Decides, for every note and folder either device knows, what a sync should do.

use std::collections::BTreeMap;

use stackpad_core::sync_model::{Entry, EntryKind};

/// What a step does, from this device's point of view.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Action {
    /// Send ours to the peer.
    Push,
    /// Take the peer's.
    Pull,
    /// The peer deleted it: delete ours.
    DeleteLocal,
    /// We deleted it: tell the peer to delete theirs.
    DeletePeer,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Step {
    pub kind: EntryKind,
    pub id: String,
    pub action: Action,
    /// Only with `Pull`: our version had changes too, so keep it in the history before replacing.
    pub keep_local_version: bool,
}

/// What the plan needs to know besides the two lists.
#[derive(Debug, Clone, Copy)]
pub struct Context<'a> {
    /// When these two devices last finished a sync, on our clock. `None` for a first sync.
    pub last_sync_at: Option<i64>,
    /// How far the peer's clock is ahead of ours (see `clock::offset`).
    pub peer_clock_offset_ms: i64,
    pub local_device: &'a str,
    pub peer_device: &'a str,
}

/// Steps for this device, sorted by kind (folders last) and id. Applying them makes both sides
/// match. Running the plan again afterwards gives no steps.
pub fn plan(local: &[Entry], peer: &[Entry], context: &Context) -> Vec<Step> {
    let mut union: BTreeMap<(EntryKind, &str), (Option<Entry>, Option<Entry>)> = BTreeMap::new();
    for entry in local {
        union.entry((entry.kind, entry.id)).or_default().0 = Some(*entry);
    }
    for entry in peer {
        union.entry((entry.kind, entry.id)).or_default().1 = Some(*entry);
    }
    let mut steps = Vec::new();
    for ((kind, id), (ours, theirs)) in union {
        if let Some((action, keep_local_version)) = decide(ours, theirs, context) {
            steps.push(Step {
                kind,
                id: id.to_string(),
                action,
                keep_local_version,
            });
        }
    }
    steps
}

fn decide(ours: Option<Entry>, theirs: Option<Entry>, context: &Context) -> Option<(Action, bool)> {
    let (ours, theirs) = match (ours, theirs) {
        (Some(ours), None) => return (!ours.deleted).then_some((Action::Push, false)),
        (None, Some(theirs)) => return (!theirs.deleted).then_some((Action::Pull, false)),
        (Some(ours), Some(theirs)) => (ours, theirs),
        (None, None) => return None,
    };
    if ours.deleted && theirs.deleted {
        return None;
    }
    if ours.deleted == theirs.deleted && ours.updated_at == theirs.updated_at {
        return None;
    }
    let their_time = theirs.updated_at - context.peer_clock_offset_ms;
    let changed = |time: i64| context.last_sync_at.is_none_or(|last| time > last);
    let (our_change, their_change) = (changed(ours.updated_at), changed(their_time));
    let we_win = match (our_change, their_change) {
        (true, false) => true,
        (false, true) => false,
        _ if ours.updated_at != their_time => ours.updated_at > their_time,
        _ if ours.deleted != theirs.deleted => !ours.deleted,
        _ => context.local_device > context.peer_device,
    };
    let both_changed = our_change && their_change;
    Some(match (we_win, ours.deleted, theirs.deleted) {
        (true, false, _) => (Action::Push, false),
        (true, true, _) => (Action::DeletePeer, false),
        (false, _, false) => (Action::Pull, both_changed && !ours.deleted),
        (false, _, true) => (Action::DeleteLocal, false),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    const N: EntryKind = EntryKind::Note;

    fn live(id: &str, at: i64) -> Entry<'_> {
        Entry {
            kind: N,
            id,
            updated_at: at,
            deleted: false,
        }
    }

    fn gone(id: &str, at: i64) -> Entry<'_> {
        Entry {
            deleted: true,
            ..live(id, at)
        }
    }

    fn ctx(last: Option<i64>, offset: i64) -> Context<'static> {
        Context {
            last_sync_at: last,
            peer_clock_offset_ms: offset,
            local_device: "b",
            peer_device: "a",
        }
    }

    fn one(local: &[Entry], peer: &[Entry], context: &Context) -> Option<(Action, bool)> {
        let steps = plan(local, peer, context);
        assert!(steps.len() <= 1);
        steps.first().map(|s| (s.action, s.keep_local_version))
    }

    #[test]
    fn only_one_side_has_it() {
        let c = ctx(None, 0);
        assert_eq!(one(&[live("x", 5)], &[], &c), Some((Action::Push, false)));
        assert_eq!(one(&[], &[live("x", 5)], &c), Some((Action::Pull, false)));
    }

    #[test]
    fn unknown_deletions_are_not_copied() {
        let c = ctx(None, 0);
        assert_eq!(one(&[gone("x", 5)], &[], &c), None);
        assert_eq!(one(&[], &[gone("x", 5)], &c), None);
        assert_eq!(one(&[gone("x", 5)], &[gone("x", 9)], &c), None);
    }

    #[test]
    fn identical_entries_need_nothing() {
        assert_eq!(
            one(&[live("x", 5)], &[live("x", 5)], &ctx(Some(1), 0)),
            None
        );
    }

    #[test]
    fn only_the_changed_side_wins_even_if_older_on_the_clock() {
        // Peer clock runs 1000 ahead; its edit at 1050 is really 50 on our clock, after the sync at 40.
        let c = ctx(Some(40), 1000);
        assert_eq!(
            one(&[live("x", 30)], &[live("x", 1050)], &c),
            Some((Action::Pull, false))
        );
        assert_eq!(
            one(&[live("x", 60)], &[live("x", 1030)], &ctx(Some(40), 1000)),
            Some((Action::Push, false))
        );
    }

    #[test]
    fn both_changed_newest_wins_and_loser_is_kept() {
        let c = ctx(Some(10), 0);
        assert_eq!(
            one(&[live("x", 20)], &[live("x", 30)], &c),
            Some((Action::Pull, true))
        );
        assert_eq!(
            one(&[live("x", 30)], &[live("x", 20)], &c),
            Some((Action::Push, false))
        );
    }

    #[test]
    fn first_sync_counts_as_both_changed() {
        assert_eq!(
            one(&[live("x", 20)], &[live("x", 30)], &ctx(None, 0)),
            Some((Action::Pull, true))
        );
    }

    #[test]
    fn deletion_against_edit_later_wins() {
        let c = ctx(Some(10), 0);
        assert_eq!(
            one(&[live("x", 20)], &[gone("x", 30)], &c),
            Some((Action::DeleteLocal, false))
        );
        assert_eq!(
            one(&[live("x", 40)], &[gone("x", 30)], &c),
            Some((Action::Push, false))
        );
        assert_eq!(
            one(&[gone("x", 30)], &[live("x", 20)], &c),
            Some((Action::DeletePeer, false))
        );
        assert_eq!(
            one(&[gone("x", 20)], &[live("x", 30)], &c),
            Some((Action::Pull, false))
        );
    }

    #[test]
    fn deletion_since_last_sync_beats_untouched_copy() {
        let c = ctx(Some(50), 0);
        assert_eq!(
            one(&[live("x", 10)], &[gone("x", 60)], &c),
            Some((Action::DeleteLocal, false))
        );
    }

    #[test]
    fn ties_prefer_live_then_larger_device_id() {
        let c = ctx(Some(10), 0);
        assert_eq!(
            one(&[live("x", 20)], &[gone("x", 20)], &c),
            Some((Action::Push, false))
        );
        assert_eq!(
            one(&[gone("x", 20)], &[live("x", 20)], &c),
            Some((Action::Pull, false))
        );
        // Both deleted at the same time needs nothing; a live entry against it is covered above.
        assert_eq!(
            one(
                &[live("x", 20)],
                &[Entry {
                    deleted: true,
                    ..live("x", 20)
                }],
                &c
            ),
            Some((Action::Push, false))
        );
    }

    #[test]
    fn folders_and_notes_with_the_same_id_are_separate() {
        let folder = Entry {
            kind: EntryKind::Folder,
            ..live("x", 5)
        };
        let steps = plan(&[live("x", 5)], &[folder], &ctx(None, 0));
        assert_eq!(steps.len(), 2);
        assert_eq!(steps[0].kind, EntryKind::Note);
        assert_eq!(steps[0].action, Action::Push);
        assert_eq!(steps[1].kind, EntryKind::Folder);
        assert_eq!(steps[1].action, Action::Pull);
    }

    fn mirror(action: Action) -> Action {
        match action {
            Action::Push => Action::Pull,
            Action::Pull => Action::Push,
            Action::DeleteLocal => Action::DeletePeer,
            Action::DeletePeer => Action::DeleteLocal,
        }
    }

    #[test]
    fn both_devices_agree_on_who_wins() {
        let offsets = [-7, 0, 5];
        for last in [None, Some(5), Some(15), Some(25)] {
            for offset in offsets {
                for a_state in [None, Some((false, 10)), Some((true, 20)), Some((false, 30))] {
                    for b_state in [None, Some((false, 10)), Some((true, 20)), Some((false, 30))] {
                        let make = |s: Option<(bool, i64)>, shift: i64| {
                            s.map(|(deleted, at)| Entry {
                                kind: N,
                                id: "x",
                                updated_at: at + shift,
                                deleted,
                            })
                        };
                        // `a` is the peer, `b` is us; a's clock is `offset` ahead of b's.
                        let a: Vec<_> = make(a_state, offset).into_iter().collect();
                        let b: Vec<_> = make(b_state, 0).into_iter().collect();
                        let b_view = Context {
                            last_sync_at: last,
                            peer_clock_offset_ms: offset,
                            local_device: "b",
                            peer_device: "a",
                        };
                        let a_view = Context {
                            last_sync_at: last.map(|t| t + offset),
                            peer_clock_offset_ms: -offset,
                            local_device: "a",
                            peer_device: "b",
                        };
                        let from_b = plan(&b, &a, &b_view);
                        let from_a = plan(&a, &b, &a_view);
                        assert_eq!(
                            from_b.len(),
                            from_a.len(),
                            "{last:?} {offset} {a_state:?} {b_state:?}"
                        );
                        for (x, y) in from_b.iter().zip(&from_a) {
                            assert_eq!(x.action, mirror(y.action));
                        }
                    }
                }
            }
        }
    }
}
