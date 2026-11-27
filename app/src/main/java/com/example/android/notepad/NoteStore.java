package com.example.android.notepad;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.CursorLoader;
import android.database.Cursor;
import android.net.Uri;
import android.text.TextUtils;
import android.text.format.DateFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

import static com.example.android.notepad.NotePad.Notes.*;

final class NoteStore {
    private static final String[] NOTE_COLUMNS = {
            _ID, COLUMN_NAME_TITLE, COLUMN_NAME_NOTE, COLUMN_NAME_MODIFICATION_DATE,
            COLUMN_NAME_CREATE_DATE, COLUMN_NAME_CATEGORY, COLUMN_NAME_PINNED, COLUMN_NAME_FOLDER,
            COLUMN_NAME_PRIORITY, COLUMN_NAME_TAGS, COLUMN_NAME_LOCKED
    };

    enum Order {
        MODIFIED(R.string.sort_modified, COLUMN_NAME_MODIFICATION_DATE + " DESC"),
        MODIFIED_ASC(R.string.sort_modified_ascending, COLUMN_NAME_MODIFICATION_DATE + " ASC"),
        CREATED(R.string.sort_created, COLUMN_NAME_CREATE_DATE + " DESC"),
        CREATED_ASC(R.string.sort_created_ascending, COLUMN_NAME_CREATE_DATE + " ASC");

        final int label;
        final String sql;

        Order(int label, String sql) {
            this.label = label;
            this.sql = COLUMN_NAME_PINNED + " DESC, " + sql + ", " + _ID + " DESC";
        }

        static Order fromName(String name) {
            for (Order option : values()) {
                if (option.name().equals(name)) {
                    return option;
                }
            }
            return MODIFIED;
        }
    }

    enum Scope { ALL, TITLE, BODY }

    static final class Note {
        final long id;
        final String title;
        final String body;
        final String category;
        final boolean pinned;
        final long folder;
        final int priority;
        final String tags;
        final boolean locked;
        final long modified;
        final long created;

        Note(Cursor cursor) {
            id = cursor.getLong(cursor.getColumnIndexOrThrow(_ID));
            title = getText(cursor, COLUMN_NAME_TITLE);
            body = getText(cursor, COLUMN_NAME_NOTE);
            category = getText(cursor, COLUMN_NAME_CATEGORY);
            pinned = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_NAME_PINNED)) != 0;
            folder = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_NAME_FOLDER));
            priority = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_NAME_PRIORITY));
            tags = getText(cursor, COLUMN_NAME_TAGS);
            locked = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_NAME_LOCKED)) != 0;
            modified = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_NAME_MODIFICATION_DATE));
            created = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_NAME_CREATE_DATE));
        }

        long lastUpdated() {
            return modified > 0 ? modified : created;
        }

        CharSequence formatUpdated(Context context) {
            long updated = lastUpdated();
            return updated > 0
                    ? DateFormat.format(context.getString(R.string.note_date_pattern), updated)
                    : context.getString(R.string.unknown_update);
        }
    }

    private final ContentResolver resolver;

    NoteStore(Context context) {
        resolver = context.getContentResolver();
    }

    static CursorLoader loader(Context context, String keyword, String category, Order order) {
        return loader(context, keyword, category, order, Scope.ALL);
    }

    static CursorLoader loader(Context context, String keyword, String category, Order order, Scope scope) {
        return loader(context, keyword, category, FolderStore.ALL, order, scope, !keyword.isEmpty());
    }

    static CursorLoader loader(Context context, String keyword, long folder, Order order,
            Scope scope, boolean hideLocked) {
        return loader(context, keyword, null, folder, order, scope, hideLocked);
    }

    private static CursorLoader loader(Context context, String keyword, String category, long folder,
            Order order, Scope scope, boolean hideLocked) {
        List<String> filters = new ArrayList<>();
        List<String> arguments = new ArrayList<>();
        if (!keyword.isEmpty()) {
            String pattern = likePattern(keyword);
            String match = " LIKE ? ESCAPE '\\'";
            if (scope == Scope.TITLE) {
                filters.add(COLUMN_NAME_TITLE + match);
            } else if (scope == Scope.BODY) {
                filters.add(COLUMN_NAME_NOTE + match);
            } else {
                filters.add("(" + COLUMN_NAME_TITLE + match + " OR " + COLUMN_NAME_NOTE + match + ")");
                arguments.add(pattern);
            }
            arguments.add(pattern);
        }
        if (category != null) {
            filters.add(COLUMN_NAME_CATEGORY + " = ?");
            arguments.add(category);
        }
        if (folder == FolderStore.LOCKED) {
            filters.add(COLUMN_NAME_LOCKED + " = 1");
        } else if (folder != FolderStore.ALL) {
            filters.add(COLUMN_NAME_FOLDER + " = ?");
            arguments.add(Long.toString(folder));
        }
        if (hideLocked) {
            filters.add(COLUMN_NAME_LOCKED + " = 0");
        }
        return new CursorLoader(context, CONTENT_URI, NOTE_COLUMNS,
                filters.isEmpty() ? null : TextUtils.join(" AND ", filters),
                arguments.isEmpty() ? null : arguments.toArray(new String[arguments.size()]),
                order.sql);
    }

    Note read(Uri uri) {
        try (Cursor cursor = resolver.query(uri, NOTE_COLUMNS, null, null, null)) {
            return cursor != null && cursor.moveToFirst() ? new Note(cursor) : null;
        }
    }

    Uri save(Uri uri, Note previous, String title, String body, String category, boolean pinned) {
        ContentValues changes = contentChanges(previous, title, body, pinned);
        if (previous == null || !previous.category.equals(category)) {
            changes.put(COLUMN_NAME_CATEGORY, category);
        }
        return saveChanges(uri, changes);
    }

    Uri save(Uri uri, Note previous, String title, String body, long folder, boolean pinned) {
        return save(uri, previous, title, body, folder, pinned, "", "");
    }

    String readFormatting(Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{COLUMN_NAME_FORMATTING}, null, null, null)) {
            return cursor != null && cursor.moveToFirst() ? cursor.getString(0) : "";
        }
    }

    Uri save(Uri uri, Note previous, String title, String body, long folder, boolean pinned,
            String previousFormatting, String formatting) {
        ContentValues changes = contentChanges(previous, title, body, pinned);
        if (previous == null || previous.folder != folder) {
            changes.put(COLUMN_NAME_FOLDER, folder);
        }
        if (!formatting.equals(previousFormatting)) {
            changes.put(COLUMN_NAME_FORMATTING, formatting);
        }
        return saveChanges(uri, changes);
    }

    private static ContentValues contentChanges(Note previous, String title, String body, boolean pinned) {
        ContentValues changes = new ContentValues();
        if (previous == null || !previous.title.equals(title)) {
            changes.put(COLUMN_NAME_TITLE, title);
        }
        if (previous == null || !previous.body.equals(body)) {
            changes.put(COLUMN_NAME_NOTE, body);
        }
        if (previous == null || previous.pinned != pinned) {
            changes.put(COLUMN_NAME_PINNED, pinned ? 1 : 0);
        }
        return changes;
    }

    private Uri saveChanges(Uri uri, ContentValues changes) {
        if (uri == null) {
            return resolver.insert(CONTENT_URI, changes);
        }
        return changes.size() == 0 || resolver.update(uri, changes, null, null) == 1 ? uri : null;
    }

    List<Note> assistantNotes(String keyword, boolean titleOnly, boolean exact, int limit) {
        String filter = COLUMN_NAME_LOCKED + "=0";
        String[] args = null;
        if (!keyword.isEmpty()) {
            if (exact) {
                filter += " AND " + COLUMN_NAME_TITLE + " = ? COLLATE NOCASE";
                args = new String[]{keyword};
            } else {
                String match = " LIKE ? ESCAPE '\\'";
                String pattern = likePattern(keyword);
                filter += " AND (" + COLUMN_NAME_TITLE + match
                        + (titleOnly ? ")" : " OR " + COLUMN_NAME_NOTE + match + ")");
                args = titleOnly ? new String[]{pattern} : new String[]{pattern, pattern};
            }
        }
        List<Note> result = new ArrayList<>();
        try (Cursor rows = resolver.query(CONTENT_URI, NOTE_COLUMNS, filter, args, Order.MODIFIED.sql + " LIMIT " + limit)) {
            while (rows != null && rows.moveToNext()) {
                result.add(new Note(rows));
            }
        }
        return result;
    }

    boolean applyAssistantChange(Note original, ContentValues values) {
        String filter = COLUMN_NAME_LOCKED + "=0 AND " + COLUMN_NAME_TITLE + "=? AND "
                + COLUMN_NAME_MODIFICATION_DATE + "=? AND " + COLUMN_NAME_CREATE_DATE + "=? AND "
                + COLUMN_NAME_FOLDER + "=? AND " + COLUMN_NAME_PINNED + "=?";
        String[] args = {original.title, Long.toString(original.modified), Long.toString(original.created),
                Long.toString(original.folder),
                original.pinned ? "1" : "0"};
        Uri note = uri(original.id);
        return (values == null ? resolver.delete(note, filter, args) : resolver.update(note, values, filter, args)) == 1;
    }

    private static String likePattern(String keyword) {
        return "%" + keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    static long[] references(List<Note> notes) {
        long[] result = new long[notes.size() * 2];
        for (int index = 0; index < notes.size(); index++) {
            Note note = notes.get(index);
            result[index * 2] = note.id;
            result[index * 2 + 1] = note.created;
        }
        return result;
    }

    List<Note> readSelected(long[] references) {
        Map<Long, Note> byId = new HashMap<>();
        try (Cursor rows = resolver.query(CONTENT_URI, NOTE_COLUMNS, selectedClause(references), null, null)) {
            while (rows != null && rows.moveToNext()) {
                Note note = new Note(rows);
                byId.put(note.id, note);
            }
        }
        List<Note> result = new ArrayList<>(byId.size());
        for (int index = 0; index < references.length; index += 2) {
            Note note = byId.get(references[index]);
            if (note != null) result.add(note);
        }
        return result;
    }

    int updateSelected(long[] references, ContentValues values, boolean requireUnlocked) {
        String where = selectedClause(references);
        if (requireUnlocked) where += " AND " + COLUMN_NAME_LOCKED + "=0";
        return resolver.update(CONTENT_URI, values, where, null);
    }

    int deleteSelected(long[] references) {
        return resolver.delete(CONTENT_URI, selectedClause(references), null);
    }

    private static String selectedClause(long[] references) {
        if (references.length == 0) return "0";
        StringBuilder filter = new StringBuilder("(" + _ID + " || ':' || COALESCE("
                + COLUMN_NAME_CREATE_DATE + ",0)) IN (");
        for (int index = 0; index < references.length; index += 2) {
            if (index > 0) filter.append(',');
            filter.append("'").append(references[index]).append(':').append(references[index + 1]).append("'");
        }
        return filter.append(')').toString();
    }

    boolean setPinned(Uri uri, boolean pinned) {
        ContentValues values = new ContentValues(1);
        values.put(COLUMN_NAME_PINNED, pinned ? 1 : 0);
        return resolver.update(uri, values, null, null) == 1;
    }

    boolean setPriority(Uri uri, int priority) {
        if (priority < 0 || priority > 5) {
            throw new IllegalArgumentException("Invalid priority");
        }
        ContentValues values = new ContentValues(1);
        values.put(COLUMN_NAME_PRIORITY, priority);
        return resolver.update(uri, values, null, null) == 1;
    }

    boolean setTags(Uri uri, String tags) {
        ContentValues values = new ContentValues(1);
        values.put(COLUMN_NAME_TAGS, tags.trim());
        return resolver.update(uri, values, COLUMN_NAME_LOCKED + "=0", null) == 1;
    }

    boolean move(Uri uri, long folder) {
        ContentValues values = new ContentValues(1);
        values.put(COLUMN_NAME_FOLDER, folder);
        return resolver.update(uri, values, null, null) == 1;
    }

    boolean setLocked(Uri uri, boolean locked) {
        ContentValues values = new ContentValues(1);
        values.put(COLUMN_NAME_LOCKED, locked ? 1 : 0);
        return resolver.update(uri, values, null, null) == 1;
    }

    boolean delete(Uri uri) {
        return resolver.delete(uri, null, null) == 1;
    }

    static Uri uri(long id) {
        return ContentUris.withAppendedId(CONTENT_URI, id);
    }

    static boolean isNoteUri(Uri uri) {
        if (uri == null || !"content".equals(uri.getScheme())
                || !NotePad.AUTHORITY.equals(uri.getAuthority())) {
            return false;
        }
        List<String> path = uri.getPathSegments();
        return path.size() == 2 && "notes".equals(path.get(0)) && path.get(1).matches("[0-9]+");
    }

    private static String getText(Cursor cursor, String column) {
        String value = cursor.getString(cursor.getColumnIndexOrThrow(column));
        return value == null ? "" : value;
    }
}
