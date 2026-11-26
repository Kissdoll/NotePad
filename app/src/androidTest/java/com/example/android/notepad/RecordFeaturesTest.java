package com.example.android.notepad;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.test.InstrumentationTestCase;

import java.util.List;

import static com.example.android.notepad.NotePad.Notes.*;

public final class RecordFeaturesTest extends InstrumentationTestCase {
    public void testDeletedNoteIsHiddenAndRestoresOriginalData() {
        Context context = getInstrumentation().getTargetContext();
        NoteStore notes = new NoteStore(context);
        FolderStore folders = new FolderStore(context);
        NoteTrash trash = new NoteTrash(context);
        long folder = folders.create(FolderStore.ROOT, "TrashTest" + System.nanoTime(), 0);
        Uri uri = notes.save(null, null, "Recycle fixture", "Original text", folder, true);
        try {
            NoteStore.Note original = notes.read(uri);
            assertTrue(notes.setPriority(uri, 4));
            assertTrue(notes.delete(uri));
            assertNull(notes.read(uri));
            assertEquals(0, folders.count(folder));
            assertTrue(notes.assistantNotes("Recycle fixture", true, true, 3).isEmpty());
            long now = System.currentTimeMillis();
            NoteTrash.Entry removed = find(trash.entries(now), original.id);
            assertNotNull(removed);
            assertEquals(60, NoteTrash.daysLeft(removed.deletedAt, now));
            assertTrue(trash.restore(removed, now));
            assertFalse(trash.remove(removed, now));
            NoteStore.Note restored = notes.read(uri);
            assertEquals(original.created, restored.created);
            assertEquals(original.modified, restored.modified);
            assertEquals(folder, restored.folder);
            assertEquals("Original text", restored.body);
            assertEquals(4, restored.priority);
            assertTrue(restored.pinned);
        } finally {
            NoteFixture.remove(context, uri);
            folders.delete(folder);
        }
    }

    public void testRetentionAtExactCutoffAndLockedTrashPreview() {
        long now = System.currentTimeMillis();
        assertEquals(0, NoteTrash.daysLeft(now - NoteTrash.RETENTION, now));
        assertEquals(1, NoteTrash.daysLeft(now - NoteTrash.RETENTION + 1, now));
        try (SQLiteDatabase db = SQLiteDatabase.create(null)) {
            new NotePadProvider.DatabaseHelper(getInstrumentation().getTargetContext()).onCreate(db);
            for (long value : new long[]{0, now - NoteTrash.RETENTION, now - NoteTrash.RETENTION + 1}) {
                ContentValues fixture = new ContentValues(1);
                fixture.put(COLUMN_NAME_DELETED, value);
                db.insertOrThrow(TABLE_NAME, null, fixture);
            }
            assertEquals(1, NoteTrash.prune(db, now));
            try (Cursor rows = db.query(TABLE_NAME, new String[]{COLUMN_NAME_DELETED}, null, null, null, null, "_id")) {
                assertEquals(2, rows.getCount());
                assertTrue(rows.moveToFirst());
                assertEquals(0L, rows.getLong(0));
                assertTrue(rows.moveToNext());
                assertEquals(now - NoteTrash.RETENTION + 1, rows.getLong(0));
            }
        }

        Context context = getInstrumentation().getTargetContext();
        NoteStore store = new NoteStore(context);
        Uri uri = store.save(null, null, "Locked trash fixture", "Private body", FolderStore.ROOT, false);
        try {
            long id = store.read(uri).id;
            assertTrue(store.setLocked(uri, true));
            assertTrue(store.delete(uri));
            NoteTrash trash = new NoteTrash(context);
            NoteTrash.Entry hidden = find(trash.entries(System.currentTimeMillis()), id);
            assertNotNull(hidden);
            assertTrue(hidden.locked);
            assertEquals("", hidden.title);
            assertEquals("", hidden.preview);
            assertTrue(trash.restore(hidden, System.currentTimeMillis()));
            assertTrue(store.read(uri).locked);
        } finally {
            NoteFixture.remove(context, uri);
        }
    }

    public void testSecondConnectionCanSkipAnUpgradeAlreadyCommitted() {
        Context context = getInstrumentation().getTargetContext();
        NotePadProvider.DatabaseHelper helper = new NotePadProvider.DatabaseHelper(context);
        try (SQLiteDatabase db = SQLiteDatabase.create(null)) {
            helper.onCreate(db);
            db.setVersion(5);
            ContentValues original = new ContentValues(1);
            original.put(COLUMN_NAME_TITLE, "Existing note");
            db.insertOrThrow(TABLE_NAME, null, original);
            helper.onUpgrade(db, 4, 5);
            try (Cursor rows = db.query(TABLE_NAME, new String[]{COLUMN_NAME_TITLE}, null, null, null, null, null)) {
                assertTrue(rows.moveToFirst());
                assertEquals("Existing note", rows.getString(0));
            }
        }
    }

    public void testDocumentIndexCanBeRemovedAndRestored() {
        Context context = getInstrumentation().getTargetContext();
        Uri fakeDocument = Uri.parse("content://" + NotePad.AUTHORITY + "/document_fixture/" + System.nanoTime());
        DocumentStore docs = new DocumentStore(context);
        docs.remember(fakeDocument, "text/markdown");
        try {
            long now = System.currentTimeMillis();
            DocumentStore.Entry record = find(docs.entries(false, now), fakeDocument);
            assertNotNull(record);
            assertEquals(DocumentStore.Kind.MARKDOWN, record.kind());
            assertTrue(docs.discard(record, now));
            assertNull(find(docs.entries(false, now), fakeDocument));
            DocumentStore.Entry deleted = find(docs.entries(true, now), fakeDocument);
            assertNotNull(deleted);
            assertEquals(60, NoteTrash.daysLeft(deleted.deletedAt, now));
            assertTrue(docs.restore(deleted, now));
            assertFalse(docs.remove(deleted, now));
            assertNotNull(find(docs.entries(false, now), fakeDocument));
        } finally {
            long now = System.currentTimeMillis();
            DocumentStore.Entry active = find(docs.entries(false, now), fakeDocument);
            if (active != null) docs.discard(active, now);
            DocumentStore.Entry deleted = find(docs.entries(true, now), fakeDocument);
            if (deleted != null) docs.remove(deleted, now);
        }
    }

    private static NoteTrash.Entry find(List<NoteTrash.Entry> rows, long id) {
        for (NoteTrash.Entry row : rows) if (row.id == id) return row;
        return null;
    }

    private static DocumentStore.Entry find(List<DocumentStore.Entry> rows, Uri uri) {
        for (DocumentStore.Entry row : rows) if (row.uri.equals(uri)) return row;
        return null;
    }
}
