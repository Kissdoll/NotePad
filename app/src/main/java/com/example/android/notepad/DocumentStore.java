package com.example.android.notepad;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class DocumentStore {
    static final Uri CHANGES = Uri.parse("content://" + NotePad.AUTHORITY + "/document_index");
    private static final String TABLE = "documents";

    enum Kind {
        PDF("PDF", "PDF", 0xFFA83848), WORD("DOC", "W", 0xFF396BA3),
        SHEET("XLS", "X", 0xFF2E7555), SLIDES("PPT", "P", 0xFFA04F31),
        TEXT("TXT", "T", 0xFF5B6F62), MARKDOWN("MD", "M", 0xFF7855A2),
        OTHER("", "◇", 0xFF5B6F62);

        final String label;
        final String mark;
        final int color;

        Kind(String label, String mark, int color) {
            this.label = label;
            this.mark = mark;
            this.color = color;
        }
    }

    static final class Entry {
        final long id;
        final Uri uri;
        final String name;
        final String mime;
        final long size;
        final long added;
        final long deletedAt;

        Entry(Cursor row) {
            id = row.getLong(0);
            uri = Uri.parse(row.getString(1));
            name = row.getString(2);
            mime = row.getString(3);
            size = row.getLong(4);
            added = row.getLong(5);
            deletedAt = row.getLong(6);
        }

        Kind kind() { return format(name, mime); }
    }

    private final Context context;

    DocumentStore(Context context) {
        this.context = context.getApplicationContext();
    }

    static void createTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE documents (_id INTEGER PRIMARY KEY AUTOINCREMENT, uri TEXT NOT NULL UNIQUE,"
                + " name TEXT NOT NULL, mime TEXT NOT NULL, size INTEGER NOT NULL,"
                + " added INTEGER NOT NULL, deleted_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX documents_deleted_at ON documents(deleted_at)");
    }

    static void keepReadAccess(Context context, Uri uri, int flags) {
        if (Build.VERSION.SDK_INT < 19 || (flags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) return;
        try {
            context.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Some providers only offer access for the current activity.
        }
    }

    void remember(Uri uri, String preferredMime) {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) throw new IllegalArgumentException("Document URI required");
        ContentResolver resolver = context.getContentResolver();
        String name = null;
        long size = -1;
        try (Cursor attrs = resolver.query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (attrs != null && attrs.moveToFirst()) {
                int display = attrs.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int length = attrs.getColumnIndex(OpenableColumns.SIZE);
                if (display >= 0) name = attrs.getString(display);
                if (length >= 0 && !attrs.isNull(length)) size = attrs.getLong(length);
            }
        } catch (RuntimeException ignored) {
            // Keep the URI even if its provider has no metadata query.
        }
        String mime = preferredMime;
        if (mime == null) {
            try {
                mime = resolver.getType(uri);
            } catch (RuntimeException ignored) {}
        }
        if (name == null || name.trim().isEmpty()) name = context.getString(R.string.document_unnamed);
        ContentValues record = new ContentValues();
        record.put("uri", uri.toString());
        record.put("name", name);
        record.put("size", size);
        record.put("mime", mime == null ? "application/octet-stream" : mime);
        record.put("added", System.currentTimeMillis());
        database().replaceOrThrow(TABLE, null, record);
        changed();
    }

    List<Entry> entries(boolean deleted, long now) {
        List<Entry> result = new ArrayList<>();
        try (Cursor rows = database().query(TABLE,
                new String[]{"_id", "uri", "name", "mime", "size", "added", "deleted_at"},
                deleted ? NoteTrash.RECENT : NoteTrash.ACTIVE, deleted ? new String[]{NoteTrash.cutoff(now)} : null,
                null, null, deleted ? "deleted_at DESC, _id DESC" : "added DESC, _id DESC")) {
            while (rows.moveToNext()) result.add(new Entry(rows));
        }
        return result;
    }

    int count() {
        try (Cursor rows = database().rawQuery("SELECT COUNT(*) FROM documents WHERE " + NoteTrash.ACTIVE, null)) {
            return rows.moveToFirst() ? rows.getInt(0) : 0;
        }
    }

    boolean discard(Entry entry, long now) {
        return setDeleted(entry, now, NoteTrash.ACTIVE, new String[]{Long.toString(entry.id)});
    }

    boolean restore(Entry entry, long now) {
        return setDeleted(entry, 0, "deleted_at=? AND " + NoteTrash.RECENT, trashArgs(entry, now));
    }

    private boolean setDeleted(Entry entry, long date, String condition, String[] args) {
        ContentValues change = new ContentValues(1);
        change.put("deleted_at", date);
        boolean updated = database().update(TABLE, change, "_id=? AND " + condition, args) == 1;
        if (updated) changed();
        return updated;
    }

    boolean remove(Entry entry, long now) {
        return database().delete(TABLE, "_id=? AND deleted_at=? AND " + NoteTrash.RECENT, trashArgs(entry, now)) == 1;
    }

    void prune(long now) {
        database().delete(TABLE, "deleted_at>0 AND deleted_at<=?", new String[]{NoteTrash.cutoff(now)});
    }

    private static String[] trashArgs(Entry entry, long now) {
        return new String[]{Long.toString(entry.id), Long.toString(entry.deletedAt), NoteTrash.cutoff(now)};
    }

    static Kind format(String name, String mime) {
        String value = name.toLowerCase(Locale.ROOT);
        if (value.endsWith(".pdf") || mime.equals("application/pdf")) return Kind.PDF;
        if (value.endsWith(".doc") || value.endsWith(".docx") || mime.contains("wordprocessingml")
                || mime.equals("application/msword")) return Kind.WORD;
        if (value.endsWith(".xls") || value.endsWith(".xlsx") || mime.contains("spreadsheetml")
                || mime.equals("application/vnd.ms-excel")) return Kind.SHEET;
        if (value.endsWith(".ppt") || value.endsWith(".pptx") || mime.contains("presentationml")
                || mime.equals("application/vnd.ms-powerpoint")) return Kind.SLIDES;
        if (value.endsWith(".md") || value.endsWith(".markdown") || mime.equals("text/markdown")) return Kind.MARKDOWN;
        if (value.endsWith(".txt") || mime.equals("text/plain")) return Kind.TEXT;
        return Kind.OTHER;
    }

    private SQLiteDatabase database() {
        return FolderStore.database(context).getWritableDatabase();
    }

    private void changed() {
        context.getContentResolver().notifyChange(CHANGES, null);
    }
}
