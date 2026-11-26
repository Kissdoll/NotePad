package com.example.android.notepad;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.example.android.notepad.NotePad.Notes.*;

final class FolderStore {
    static final long ALL = -1;
    static final long LOCKED = -2;
    static final long ROOT = 0;
    static final int NAME_LIMIT = 40;
    static final String TABLE = "folders";

    private static NotePadProvider.DatabaseHelper helper;
    private final Context context;

    FolderStore(Context context) {
        this.context = context.getApplicationContext();
    }

    static synchronized NotePadProvider.DatabaseHelper database(Context context) {
        if (helper == null) {
            helper = new NotePadProvider.DatabaseHelper(context);
        }
        return helper;
    }

    static void createTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " (_id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " parent_id INTEGER NOT NULL DEFAULT 0, name TEXT COLLATE NOCASE NOT NULL,"
                + " color INTEGER NOT NULL DEFAULT 0, UNIQUE(parent_id, name))");
        db.execSQL("CREATE INDEX note_folder_index ON notes(folder_id)");
    }

    static final class Folder {
        final long id;
        final long parent;
        final String name;
        final int color;
        final int count;

        Folder(Cursor cursor) {
            id = cursor.getLong(0);
            parent = cursor.getLong(1);
            name = cursor.getString(2);
            color = cursor.getInt(3);
            count = cursor.getInt(4);
        }
    }

    static final class Tree {
        final List<Folder> folders;
        private final Map<Long, Folder> byId = new HashMap<>();
        private final Map<Long, List<Folder>> byParent = new HashMap<>();

        Tree(List<Folder> folders) {
            this.folders = folders;
            for (Folder folder : folders) {
                byId.put(folder.id, folder);
                List<Folder> children = byParent.get(folder.parent);
                if (children == null) {
                    children = new ArrayList<>();
                    byParent.put(folder.parent, children);
                }
                children.add(folder);
            }
        }

        List<Folder> children(long parent) {
            List<Folder> children = byParent.get(parent);
            return children == null ? Collections.emptyList() : children;
        }

        Folder find(long id) {
            return byId.get(id);
        }

        boolean inside(long id, long ancestor) {
            Set<Long> visited = new HashSet<>();
            for (Folder current = find(id); current != null && visited.add(current.id); current = find(current.parent)) {
                if (current.id == ancestor) {
                    return true;
                }
            }
            return false;
        }

        String path(Folder folder) {
            StringBuilder path = new StringBuilder(folder.name);
            Set<Long> visited = new HashSet<>();
            visited.add(folder.id);
            for (Folder parent = find(folder.parent); parent != null && visited.add(parent.id); parent = find(parent.parent)) {
                path.insert(0, parent.name + " / ");
            }
            return path.toString();
        }
    }

    Tree tree() {
        return tree(false);
    }

    Tree tree(boolean hideLocked) {
        return tree(database(context).getReadableDatabase(), hideLocked);
    }

    private static Tree tree(SQLiteDatabase db) {
        return tree(db, false);
    }

    private static Tree tree(SQLiteDatabase db, boolean hideLocked) {
        List<Folder> folders = new ArrayList<>();
        try (Cursor cursor = db.rawQuery("SELECT f._id, f.parent_id, f.name, f.color, COUNT(n._id)"
                + " FROM folders f LEFT JOIN notes n ON n.folder_id=f._id AND n.deleted_at=0"
                + (hideLocked ? " AND n.locked=0" : "") + " GROUP BY f._id"
                + " ORDER BY f.name COLLATE NOCASE, f._id", null)) {
            while (cursor.moveToNext()) {
                folders.add(new Folder(cursor));
            }
        }
        return new Tree(folders);
    }

    String name(long folder) {
        if (folder == ALL) {
            return context.getString(R.string.all_notes);
        }
        if (folder == LOCKED) {
            return context.getString(R.string.locked_notes);
        }
        if (folder == ROOT) {
            return context.getString(R.string.uncategorized);
        }
        Folder entry = tree().find(folder);
        return entry != null ? entry.name : context.getString(R.string.uncategorized);
    }

    int count(long folder) {
        return count(folder, false);
    }

    int count(long folder, boolean hideLocked) {
        String selection = NoteTrash.ACTIVE;
        if (folder != ALL) selection += " AND " + (folder == LOCKED ? COLUMN_NAME_LOCKED + "=1" : COLUMN_NAME_FOLDER + "=?");
        if (hideLocked && folder != LOCKED) selection += " AND " + COLUMN_NAME_LOCKED + "=0";
        String[] args = folder >= ROOT ? key(folder) : null;
        try (Cursor cursor = database(context).getReadableDatabase().query(TABLE_NAME,
                new String[]{"COUNT(*)"}, selection, args, null, null, null)) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    long create(long parent, String name, int color) {
        SQLiteDatabase db = database(context).getWritableDatabase();
        long id;
        db.beginTransaction();
        try {
            requireFolder(db, parent);
            ContentValues values = new ContentValues();
            values.put("parent_id", parent);
            values.put("name", checkedName(name));
            values.put("color", color);
            id = db.insertOrThrow(TABLE, null, values);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed();
        return id;
    }

    void rename(long id, String name) {
        SQLiteDatabase db = database(context).getWritableDatabase();
        String normalized = checkedName(name);
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("name", normalized);
            changeFolder(db, id, values);
            values.clear();
            values.put(COLUMN_NAME_CATEGORY, normalized);
            db.update(TABLE_NAME, values, COLUMN_NAME_FOLDER + "=?", key(id));
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed();
    }

    void recolor(long id, int color) {
        ContentValues values = new ContentValues();
        values.put("color", color);
        changeFolder(database(context).getWritableDatabase(), id, values);
        changed();
    }

    void move(long id, long parent) {
        SQLiteDatabase db = database(context).getWritableDatabase();
        db.beginTransaction();
        try {
            requireFolder(db, parent);
            if (id == parent || tree(db).inside(parent, id)) {
                throw new IllegalArgumentException("A folder cannot contain itself");
            }
            ContentValues values = new ContentValues();
            values.put("parent_id", parent);
            changeFolder(db, id, values);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed();
    }

    void delete(long id) {
        SQLiteDatabase db = database(context).getWritableDatabase();
        db.beginTransaction();
        try {
            Tree tree = tree(db);
            if (tree.find(id) == null) {
                throw new IllegalArgumentException("Folder no longer exists");
            }
            ContentValues unfiled = new ContentValues();
            unfiled.put(COLUMN_NAME_FOLDER, ROOT);
            unfiled.put(COLUMN_NAME_CATEGORY, "");
            for (Folder folder : tree.folders) {
                if (tree.inside(folder.id, id)) {
                    db.update(TABLE_NAME, unfiled, COLUMN_NAME_FOLDER + "=?", key(folder.id));
                    db.delete(TABLE, "_id=?", key(folder.id));
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        changed();
    }

    static void fillNoteFolder(SQLiteDatabase db, ContentValues values, long id) {
        values.put(COLUMN_NAME_FOLDER, id);
        values.put(COLUMN_NAME_CATEGORY, requireFolder(db, id));
    }

    static long legacyFolder(SQLiteDatabase db, String name) {
        if (name == null || name.trim().isEmpty()) {
            return ROOT;
        }
        ContentValues values = new ContentValues();
        values.put("name", checkedName(name));
        db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE);
        try (Cursor cursor = db.query(TABLE, new String[]{"_id"}, "parent_id=0 AND name=?",
                new String[]{name.trim()}, null, null, null)) {
            if (cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        }
        throw new IllegalArgumentException("Invalid folder name");
    }

    private static String requireFolder(SQLiteDatabase db, long id) {
        if (id == ROOT) {
            return "";
        }
        try (Cursor cursor = db.query(TABLE, new String[]{"name"}, "_id=?", key(id), null, null, null)) {
            if (cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        }
        throw new IllegalArgumentException("Folder no longer exists");
    }

    private static String checkedName(String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.length() > NAME_LIMIT) {
            throw new IllegalArgumentException("Invalid folder name");
        }
        return trimmed;
    }

    private static void changeFolder(SQLiteDatabase db, long id, ContentValues values) {
        if (db.update(TABLE, values, "_id=?", key(id)) != 1) {
            throw new IllegalArgumentException("Folder no longer exists");
        }
    }

    private static String[] key(long id) {
        return new String[]{Long.toString(id)};
    }

    private void changed() {
        context.getContentResolver().notifyChange(CONTENT_URI, null);
    }
}
