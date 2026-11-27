package com.example.android.notepad;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.example.android.notepad.NotePad.Notes.*;

final class NoteTrash {
    static final int RETENTION_DAYS = 60;
    private static final long DAY = 24 * 60 * 60 * 1000L;
    static final long RETENTION = RETENTION_DAYS * DAY;
    static final String ACTIVE = COLUMN_NAME_DELETED + "=0";
    static final String RECENT = COLUMN_NAME_DELETED + ">0 AND " + COLUMN_NAME_DELETED + ">?";
    private static final String EXPIRED = COLUMN_NAME_DELETED + ">0 AND " + COLUMN_NAME_DELETED + "<=?";
    private static final String MATCH_ENTRY = _ID + "=? AND " + COLUMN_NAME_DELETED + "=? AND " + RECENT;

    static final class Entry {
        final long id;
        final String title;
        final String preview;
        final boolean locked;
        final long deletedAt;

        Entry(Cursor row) {
            id = row.getLong(0);
            title = row.getString(1);
            preview = row.getString(2);
            locked = row.getInt(3) != 0;
            deletedAt = row.getLong(4);
        }
    }

    private final Context context;

    NoteTrash(Context context) {
        this.context = context.getApplicationContext();
    }

    List<Entry> entries(long now) {
        List<Entry> entries = new ArrayList<>();
        try (Cursor rows = database().query(TABLE_NAME,
                new String[]{_ID, "CASE WHEN locked=0 THEN COALESCE(title,'') ELSE '' END",
                        "CASE WHEN locked=0 THEN substr(COALESCE(note,''),1,320) ELSE '' END",
                        COLUMN_NAME_LOCKED, COLUMN_NAME_DELETED},
                RECENT, new String[]{cutoff(now)}, null, null, COLUMN_NAME_DELETED + " DESC, " + _ID + " DESC")) {
            while (rows.moveToNext()) entries.add(new Entry(rows));
        }
        return entries;
    }

    int count(long now) {
        try (Cursor rows = database().rawQuery("SELECT COUNT(*) FROM " + TABLE_NAME + " WHERE " + RECENT,
                new String[]{cutoff(now)})) {
            return rows.moveToFirst() ? rows.getInt(0) : 0;
        }
    }

    boolean restore(Entry entry, long now) {
        ContentValues values = new ContentValues(1);
        values.put(COLUMN_NAME_DELETED, 0);
        int rows = database().update(TABLE_NAME, values, MATCH_ENTRY, args(entry, now));
        if (rows > 0) context.getContentResolver().notifyChange(CONTENT_URI, null);
        return rows == 1;
    }

    boolean remove(Entry entry, long now) {
        return removeWithPhotos(MATCH_ENTRY, args(entry, now)) == 1;
    }

    int prune(long now) {
        return removeWithPhotos(EXPIRED, new String[]{cutoff(now)});
    }

    static int prune(SQLiteDatabase db, long now) {
        return db.delete(TABLE_NAME, EXPIRED, new String[]{cutoff(now)});
    }

    private int removeWithPhotos(String selection, String[] arguments) {
        SQLiteDatabase db = database();
        Set<String> photos = new HashSet<>();
        int removed;
        db.beginTransaction();
        try {
            try (Cursor rows = db.query(TABLE_NAME, new String[]{COLUMN_NAME_FORMATTING},
                    selection, arguments, null, null, null)) {
                while (rows.moveToNext()) NoteFormatting.collectPhotos(rows.getString(0), photos);
            }
            removed = db.delete(TABLE_NAME, selection, arguments);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        for (String photo : photos) {
            try (Cursor references = db.query(TABLE_NAME, new String[]{_ID},
                    COLUMN_NAME_FORMATTING + " LIKE ?",
                    new String[]{"%\"" + photo + "\"%"}, null, null, null, "1")) {
                if (!references.moveToFirst()) NoteImages.file(context, photo).delete();
            }
        }
        return removed;
    }

    static int daysLeft(long deletedAt, long now) {
        long remaining = RETENTION - Math.max(0, now - deletedAt);
        return remaining > 0 ? (int) ((remaining + DAY - 1) / DAY) : 0;
    }

    static String cutoff(long now) {
        return Long.toString(now - RETENTION);
    }

    private static String[] args(Entry entry, long now) {
        return new String[]{Long.toString(entry.id), Long.toString(entry.deletedAt), cutoff(now)};
    }

    private SQLiteDatabase database() {
        return FolderStore.database(context).getWritableDatabase();
    }
}
