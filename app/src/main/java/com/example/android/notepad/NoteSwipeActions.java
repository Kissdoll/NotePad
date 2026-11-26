package com.example.android.notepad;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

final class NoteSwipeActions {
    interface Listener {
        void close();
        void showImportance(long noteId);
        void changeLock(NoteStore.Note note);
    }

    interface Change {
        boolean apply();
    }

    private static final int[] PRIORITY_COLORS = {
            0xFF397F67, 0xFF327599, 0xFF84621B, 0xFFAB522D, 0xFFAF4146
    };

    private final Activity activity;
    private final NoteStore notes;
    private final FolderStore folders;
    private final Listener listener;
    private final WorkspaceViews views;

    NoteSwipeActions(Activity activity, NoteStore notes, FolderStore folders, Listener listener) {
        this.activity = activity;
        this.notes = notes;
        this.folders = folders;
        this.listener = listener;
        views = new WorkspaceViews(activity);
    }

    void bind(FrameLayout panel, NoteStore.Note note, boolean importance) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER);
        row.setPadding(dp(6), 0, dp(6), 0);
        LinearLayout content = new LinearLayout(activity);
        content.setGravity(Gravity.CENTER);
        content.setOrientation(LinearLayout.VERTICAL);
        panel.addView(content, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        if (importance) {
            TextView title = label(activity.getString(R.string.importance), 13, R.color.ink);
            title.setTypeface(null, Typeface.BOLD);
            content.addView(title);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
        rowParams.topMargin = importance ? dp(4) : 0;
        content.addView(row, rowParams);
        if (importance) {
            importance(row, note);
        } else {
            actions(row, note);
        }
    }

    private void actions(LinearLayout row, NoteStore.Note note) {
        Uri uri = NoteStore.uri(note.id);
        int pin = note.pinned ? R.string.unpin_note : R.string.pinned;
        views.action(row, NoteIcons.Icon.PIN, pin,
                note.pinned ? color(R.color.pin_background) : color(R.color.accent_soft),
                note.pinned ? color(R.color.pin_text) : color(R.color.accent),
                true, anchor -> {
                    NoteActions.setPinned(activity, notes, uri, !note.pinned);
                    listener.close();
                });
        views.action(row, NoteIcons.Icon.TAG, R.string.tags, color(R.color.accent_soft),
                color(R.color.accent), !note.locked, anchor -> tags(note));
        views.action(row, note.locked ? NoteIcons.Icon.UNLOCK : NoteIcons.Icon.LOCK,
                note.locked ? R.string.unlock_note : R.string.lock_note,
                color(R.color.accent_soft), color(R.color.accent), true, anchor -> {
                    listener.close();
                    listener.changeLock(note);
                });
        views.action(row, NoteIcons.Icon.DELETE, R.string.remove_note, 0xFFF6E5E3, 0xFF992E39,
                true, anchor -> NoteActions.confirmDelete(activity, notes, uri, listener::close));
        views.action(row, NoteIcons.Icon.MORE, R.string.more_actions, color(R.color.accent_soft),
                color(R.color.accent), true, anchor -> more(anchor, note));
    }

    private void importance(LinearLayout row, NoteStore.Note note) {
        Uri uri = NoteStore.uri(note.id);
        for (int level = 1; level <= PRIORITY_COLORS.length; level++) {
            final int chosen = level;
            int tint = PRIORITY_COLORS[level - 1];
            boolean active = note.priority == level;
            TextView number = label(Integer.toString(level), 15, R.color.ink);
            number.setTypeface(null, Typeface.BOLD);
            number.setTextColor(active ? Color.WHITE : tint);
            number.setBackgroundDrawable(FolderSidebar.rounded(active ? tint : (tint & 0x00FFFFFF) | 0x19000000,
                    dp(24)));
            number.setContentDescription(activity.getString(R.string.priority_level, level));
            number.setSelected(active);
            LinearLayout cell = cell(row);
            cell.addView(number, new LinearLayout.LayoutParams(dp(36), dp(36)));
            cell.setContentDescription(number.getContentDescription());
            cell.setSelected(active);
            cell.setOnClickListener(view -> update(() -> notes.setPriority(uri, chosen)));
        }
        if (note.priority > 0) {
            TextView reset = label(activity.getString(R.string.priority_clear_short), 12, R.color.accent);
            reset.setMinHeight(dp(44));
            reset.setContentDescription(activity.getString(R.string.priority_clear));
            reset.setOnClickListener(view -> update(() -> notes.setPriority(uri, 0)));
            row.addView(reset, new LinearLayout.LayoutParams(0, -2, 1f));
        }
    }

    private LinearLayout cell(LinearLayout row) {
        LinearLayout cell = new LinearLayout(activity);
        cell.setGravity(Gravity.CENTER);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setMinimumHeight(dp(48));
        row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        return cell;
    }

    private void tags(NoteStore.Note note) {
        FolderDialogs.text(activity, R.string.tags, R.string.tags_hint, note.tags, 120,
                value -> {
                    if (!notes.setTags(NoteStore.uri(note.id), value)) {
                        FolderDialogs.feedback(activity, R.string.note_missing);
                    }
                    listener.close();
                });
    }

    private void more(View anchor, NoteStore.Note note) {
        PopupMenu menu = new PopupMenu(activity, anchor);
        menu.getMenu().add(0, 1, 0, R.string.move_item);
        menu.getMenu().add(0, 2, 1, R.string.importance);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                FolderDialogs.choose(activity, folders, R.string.move_item, note.folder, 0,
                        folder -> {
                            if (!notes.move(NoteStore.uri(note.id), folder)) {
                                FolderDialogs.feedback(activity, R.string.note_missing);
                            }
                            listener.close();
                        });
            } else {
                listener.showImportance(note.id);
            }
            return true;
        });
        menu.show();
    }

    private void update(Change change) {
        if (FolderDialogs.attempt(activity, () -> {
            if (!change.apply()) {
                FolderDialogs.feedback(activity, R.string.note_missing);
            }
        })) {
            listener.close();
        }
    }

    private TextView label(String text, int size, int resource) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color(resource));
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private int color(int resource) {
        return activity.getResources().getColor(resource);
    }

    private int dp(int value) {
        return FolderDialogs.dp(activity, value);
    }
}
