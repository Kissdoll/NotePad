package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.example.android.notepad.NotePad.Notes.*;

final class NoteSelection {
    interface Mode {
        void changed(boolean active);
    }

    interface Operation {
        int apply(long[] references);
    }

    private static final int AUTHENTICATE = 51;
    private static final int SAVE_DOCUMENT = 52;
    private final Activity activity;
    private final NoteStore store;
    private final FolderStore folders;
    private final NoteCardsAdapter cards;
    private final WorkspaceViews views;
    private final View regularHeader;
    private final LinearLayout header;
    private final LinearLayout toolbar;
    private final TextView count;
    private final Button all;
    private final Mode mode;
    private final Map<Long, Long> selected = new LinkedHashMap<>();
    private boolean active;
    private long[] pendingLock;
    private boolean lockTarget;
    private long[] pendingExport;
    private NoteExport.Format exportFormat;

    NoteSelection(Activity activity, NoteStore store, FolderStore folders, NoteCardsAdapter cards,
            LinearLayout container, View regularHeader, Mode mode) {
        this.activity = activity;
        this.store = store;
        this.folders = folders;
        this.cards = cards;
        this.mode = mode;
        this.regularHeader = regularHeader;
        views = new WorkspaceViews(activity);

        header = views.row();
        header.setPadding(views.dp(20), views.dp(14), views.dp(20), views.dp(12));
        all = views.button(R.string.selection_all, button -> toggleAll());
        header.addView(all, new LinearLayout.LayoutParams(views.dp(80), views.dp(48)));
        count = views.text("", 19, R.color.ink, true);
        count.setGravity(Gravity.CENTER);
        header.addView(count, new LinearLayout.LayoutParams(0, -2, 1));
        Button cancel = views.button(R.string.cancel, button -> close());
        header.addView(cancel, new LinearLayout.LayoutParams(views.dp(80), views.dp(48)));
        header.setVisibility(View.GONE);
        container.addView(header, 0, new LinearLayout.LayoutParams(-1, -2));

        toolbar = views.row();
        toolbar.setPadding(views.dp(5), views.dp(9), views.dp(5), views.dp(9));
        toolbar.setBackgroundResource(R.drawable.note_surface);
        LinearLayout.LayoutParams bar = new LinearLayout.LayoutParams(-1, -2);
        bar.setMargins(views.dp(16), views.dp(6), views.dp(16), views.dp(10));
        toolbar.setVisibility(View.GONE);
        container.addView(toolbar, bar);
    }

    boolean isActive() {
        return active;
    }

    void select(int position) {
        Cursor row = (Cursor) cards.getItem(position);
        if (row == null) return;
        long id = row.getLong(row.getColumnIndexOrThrow(_ID));
        if (!active) {
            active = true;
            mode.changed(true);
        }
        if (selected.containsKey(id)) selected.remove(id);
        else selected.put(id, row.getLong(row.getColumnIndexOrThrow(COLUMN_NAME_CREATE_DATE)));
        render();
    }

    boolean close() {
        if (!active) return false;
        active = false;
        selected.clear();
        mode.changed(false);
        render();
        return true;
    }

    void rowsChanged() {
        if (!active || cards.getCursor() == null) return;
        Set<Long> present = new HashSet<>();
        for (NoteStore.Note note : checkedNotes()) present.add(note.id);
        selected.keySet().retainAll(present);
        if (cards.getCount() == 0) close();
        else render();
    }

    private void toggleAll() {
        int size = cards.getCount();
        if (selected.size() == size) {
            selected.clear();
        } else {
            Cursor rows = cards.getCursor();
            if (rows != null) {
                int previous = rows.getPosition();
                int id = rows.getColumnIndexOrThrow(_ID);
                int created = rows.getColumnIndexOrThrow(COLUMN_NAME_CREATE_DATE);
                for (int index = 0; index < size; index++) {
                    if (rows.moveToPosition(index)) selected.put(rows.getLong(id), rows.getLong(created));
                }
                rows.moveToPosition(previous);
            }
        }
        render();
    }

    private List<NoteStore.Note> checkedNotes() {
        List<NoteStore.Note> notes = new ArrayList<>(selected.size());
        Cursor rows = cards.getCursor();
        if (rows == null || selected.isEmpty()) return notes;
        int previous = rows.getPosition();
        int idColumn = rows.getColumnIndexOrThrow(_ID);
        int created = rows.getColumnIndexOrThrow(COLUMN_NAME_CREATE_DATE);
        for (int index = 0; index < rows.getCount() && notes.size() < selected.size(); index++) {
            if (!rows.moveToPosition(index)) continue;
            Long selectedAt = selected.get(rows.getLong(idColumn));
            if (selectedAt != null && selectedAt == rows.getLong(created)) notes.add(new NoteStore.Note(rows));
        }
        rows.moveToPosition(previous);
        return notes;
    }

    private void render() {
        regularHeader.setVisibility(active ? View.GONE : View.VISIBLE);
        header.setVisibility(active ? View.VISIBLE : View.GONE);
        toolbar.setVisibility(active ? View.VISIBLE : View.GONE);
        cards.select(active ? selected.keySet() : null);
        if (!active) return;
        count.setText(activity.getString(R.string.selection_count, selected.size()));
        all.setText(cards.getCount() > 0 && selected.size() == cards.getCount()
                ? R.string.selection_clear_all : R.string.selection_all);
        all.setEnabled(cards.getCount() > 0);
        List<NoteStore.Note> notes = checkedNotes();
        boolean enabled = !notes.isEmpty();
        boolean pinned = enabled && allPinned(notes);
        boolean locked = enabled && allLocked(notes);
        toolbar.removeAllViews();
        int accent = views.color(R.color.accent);
        int soft = views.color(R.color.accent_soft);
        views.action(toolbar, NoteIcons.Icon.PIN, pinned ? R.string.unpin_note : R.string.pinned,
                pinned ? views.color(R.color.pin_background) : soft, accent, enabled,
                view -> apply(notes, refs -> store.updateSelected(refs, value(COLUMN_NAME_PINNED, pinned ? 0 : 1), false)));
        views.action(toolbar, locked ? NoteIcons.Icon.UNLOCK : NoteIcons.Icon.LOCK,
                locked ? R.string.unlock_note : R.string.lock_note, soft, accent, enabled, view -> requestLock(notes));
        views.action(toolbar, NoteIcons.Icon.DELETE, R.string.remove_note, 0xFFF6E5E3, 0xFF992E39,
                enabled, view -> confirmDelete(notes));
        views.action(toolbar, NoteIcons.Icon.MOVE, R.string.move_item, soft, accent,
                enabled, view -> move(notes));
        views.action(toolbar, NoteIcons.Icon.MORE, R.string.more_actions, soft, accent,
                enabled, view -> more(view, notes));
    }

    private static boolean allPinned(List<NoteStore.Note> notes) {
        for (NoteStore.Note note : notes) {
            if (!note.pinned) return false;
        }
        return true;
    }

    private static boolean allLocked(List<NoteStore.Note> notes) {
        for (NoteStore.Note note : notes) {
            if (!note.locked) return false;
        }
        return true;
    }

    private static boolean containsLocked(List<NoteStore.Note> notes) {
        for (NoteStore.Note note : notes) {
            if (note.locked) return true;
        }
        return false;
    }

    void requestLock(List<NoteStore.Note> notes) {
        if (pendingLock != null || notes.isEmpty()) return;
        lockTarget = !allLocked(notes);
        pendingLock = NoteStore.references(notes);
        NoteLock.request(activity, AUTHENTICATE, () -> pendingLock = null);
    }

    private void confirmDelete(List<NoteStore.Note> notes) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.delete_note)
                .setMessage(activity.getString(R.string.selection_confirm_delete, notes.size()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.remove_note, (dialog, which) -> apply(notes, store::deleteSelected))
                .show();
    }

    private void move(List<NoteStore.Note> notes) {
        long current = notes.get(0).folder;
        for (NoteStore.Note note : notes) {
            if (note.folder != current) {
                current = FolderStore.ALL;
                break;
            }
        }
        FolderDialogs.choose(activity, folders, R.string.move_item, current, 0,
                destination -> apply(notes, refs -> store.updateSelected(refs, value(COLUMN_NAME_FOLDER, destination), false)));
    }

    private void more(View anchor, List<NoteStore.Note> notes) {
        boolean locked = containsLocked(notes);
        ListPopupWindow popup = new ListPopupWindow(activity);
        popup.setAnchorView(anchor);
        popup.setModal(true);
        popup.setBackgroundDrawable(activity.getResources().getDrawable(R.drawable.note_surface));
        int width = views.dp(164);
        popup.setContentWidth(width);
        popup.setHorizontalOffset(anchor.getWidth() - width);
        popup.setAdapter(new ArrayAdapter<Integer>(activity, android.R.layout.simple_list_item_1,
                new Integer[]{R.string.tags, R.string.selection_export}) {
            @Override
            public boolean areAllItemsEnabled() { return !locked; }

            @Override
            public boolean isEnabled(int position) { return position != 0 || !locked; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                LinearLayout item = views.row();
                item.setMinimumHeight(views.dp(51));
                item.setPadding(views.dp(14), 0, views.dp(14), 0);
                ImageView icon = new ImageView(activity);
                icon.setScaleType(ImageView.ScaleType.CENTER);
                NoteIcons.show(icon, position == 0 ? NoteIcons.Icon.TAG : NoteIcons.Icon.EXPORT, views.color(R.color.accent));
                item.addView(icon, new LinearLayout.LayoutParams(views.dp(30), views.dp(44)));
                TextView title = views.text(activity.getString(getItem(position)), 16, R.color.ink, false);
                LinearLayout.LayoutParams label = new LinearLayout.LayoutParams(-2, -2);
                label.leftMargin = views.dp(8);
                item.addView(title, label);
                if (!isEnabled(position)) item.setAlpha(0.45f);
                return item;
            }
        });
        popup.setOnItemClickListener((parent, view, position, id) -> {
            popup.dismiss();
            if (position == 0) tags(notes);
            else if (locked) FolderDialogs.feedback(activity, R.string.export_unlock_first);
            else NoteExport.showFormats(activity, format -> startExport(notes, format));
        });
        popup.show();
    }

    private void tags(List<NoteStore.Note> notes) {
        String common = notes.get(0).tags;
        for (NoteStore.Note note : notes) {
            if (!note.tags.equals(common)) {
                common = "";
                break;
            }
        }
        FolderDialogs.text(activity, R.string.tags, R.string.tags_hint, common, 120, value -> {
            ContentValues change = new ContentValues(1);
            change.put(COLUMN_NAME_TAGS, value);
            apply(notes, refs -> store.updateSelected(refs, change, true));
        });
    }

    private void apply(List<NoteStore.Note> notes, Operation operation) {
        FolderDialogs.attempt(activity, () -> {
            int updated = operation.apply(NoteStore.references(notes));
            if (updated != notes.size()) FolderDialogs.feedback(activity, R.string.selection_changed);
            if (updated > 0) close();
        });
    }

    private void startExport(List<NoteStore.Note> notes, NoteExport.Format format) {
        if (pendingExport != null) return;
        pendingExport = NoteStore.references(notes);
        exportFormat = format;
        String fileName = notes.size() > 1 ? activity.getString(R.string.selection_export_name)
                : notes.get(0).title.trim().isEmpty() ? activity.getString(R.string.untitled) : notes.get(0).title;
        if (!NoteExport.chooseDestination(activity, SAVE_DOCUMENT, format, fileName)) pendingExport = null;
    }

    boolean onActivityResult(int request, int result, Intent data) {
        if (request == AUTHENTICATE) {
            long[] refs = pendingLock;
            pendingLock = null;
            if (result == Activity.RESULT_OK && refs != null) {
                FolderDialogs.attempt(activity, () -> changeLock(refs));
            }
            return true;
        }
        if (request == SAVE_DOCUMENT) {
            long[] refs = pendingExport;
            pendingExport = null;
            if (result == Activity.RESULT_OK && data != null && data.getData() != null
                    && refs != null && exportFormat != null) {
                NoteExport.export(activity, data, exportFormat, refs);
            }
            return true;
        }
        return false;
    }

    private void changeLock(long[] refs) {
        final int updated = store.updateSelected(refs, value(COLUMN_NAME_LOCKED, lockTarget ? 1 : 0), false);
        if (lockTarget) {
            for (NoteStore.Note note : store.readSelected(refs)) {
                activity.revokeUriPermission(NoteStore.uri(note.id), Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
        }
        if (updated != refs.length / 2) FolderDialogs.feedback(activity, R.string.selection_changed);
        if (updated > 0) close();
    }

    void save(Bundle state) {
        if (active) {
            long[] items = new long[selected.size() * 2];
            int index = 0;
            for (Map.Entry<Long, Long> item : selected.entrySet()) {
                items[index++] = item.getKey();
                items[index++] = item.getValue();
            }
            state.putLongArray("selection_ids", items);
        }
        state.putLongArray("selection_lock", pendingLock);
        state.putBoolean("selection_lock_target", lockTarget);
        state.putLongArray("selection_export", pendingExport);
        if (pendingExport != null) state.putInt("selection_export_format", exportFormat.ordinal());
    }

    void restore(Bundle state) {
        if (state == null) return;
        pendingLock = state.getLongArray("selection_lock");
        lockTarget = state.getBoolean("selection_lock_target");
        pendingExport = state.getLongArray("selection_export");
        if (pendingExport != null) exportFormat = NoteExport.Format.values()[state.getInt("selection_export_format")];
        long[] items = state.getLongArray("selection_ids");
        if (items != null) {
            active = true;
            for (int index = 0; index < items.length; index += 2) selected.put(items[index], items[index + 1]);
            mode.changed(true);
            render();
        }
    }

    private static ContentValues value(String column, long number) {
        ContentValues change = new ContentValues(1);
        change.put(column, number);
        return change;
    }
}
