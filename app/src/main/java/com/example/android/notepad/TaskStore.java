package com.example.android.notepad;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

final class TaskStore extends SQLiteOpenHelper {
    private static final String TABLE = "tasks";
    private static TaskStore instance;

    static synchronized TaskStore get(Context context) {
        if (instance == null) {
            instance = new TaskStore(context.getApplicationContext());
        }
        return instance;
    }

    private TaskStore(Context context) {
        super(context, "note_tasks.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks (_id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL,"
                + " due INTEGER NOT NULL DEFAULT 0, done INTEGER NOT NULL DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}

    static final class Task {
        final long id;
        final String title;
        final long due;
        final boolean done;

        Task(Cursor row) {
            id = row.getLong(0);
            title = row.getString(1);
            due = row.getLong(2);
            done = row.getInt(3) != 0;
        }
    }

    List<Task> tasks(boolean deadlineFirst) {
        String order = deadlineFirst ? "done, due=0, due, _id DESC" : "done, _id DESC";
        List<Task> result = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(TABLE, new String[]{"_id", "title", "due", "done"},
                null, null, null, null, order)) {
            while (cursor.moveToNext()) {
                result.add(new Task(cursor));
            }
        }
        return result;
    }

    long save(Task task, String title, long due) {
        String normalized = title.trim();
        if (normalized.isEmpty() || normalized.length() > 160) {
            throw new IllegalArgumentException("Invalid task title");
        }
        ContentValues values = new ContentValues();
        values.put("title", normalized);
        values.put("due", due);
        SQLiteDatabase db = getWritableDatabase();
        if (task == null) {
            return db.insertOrThrow(TABLE, null, values);
        }
        return db.update(TABLE, values, "_id=?", id(task)) == 1 ? task.id : -1;
    }

    boolean complete(Task task, boolean completed) {
        ContentValues values = new ContentValues();
        values.put("done", completed ? 1 : 0);
        return getWritableDatabase().update(TABLE, values, "_id=?", id(task)) == 1;
    }

    boolean delete(Task task) {
        return getWritableDatabase().delete(TABLE, "_id=?", id(task)) == 1;
    }

    private static String[] id(Task task) {
        return new String[]{Long.toString(task.id)};
    }
}
