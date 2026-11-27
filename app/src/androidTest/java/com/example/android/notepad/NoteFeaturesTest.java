package com.example.android.notepad;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.CursorLoader;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.test.InstrumentationTestCase;
import android.test.RenamingDelegatingContext;

import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static com.example.android.notepad.NotePad.Notes.*;

public class NoteFeaturesTest extends InstrumentationTestCase {
    private final List<Uri> inserted = new ArrayList<>();
    private Context context;
    private NoteStore store;
    private ContentResolver resolver;
    private String category;

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        context = getInstrumentation().getTargetContext();
        resolver = context.getContentResolver();
        store = new NoteStore(context);
        category = "test-" + System.nanoTime();
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            for (Uri uri : inserted) {
                NoteFixture.remove(context, uri);
            }
            FolderStore folders = new FolderStore(context);
            for (FolderStore.Folder folder : folders.tree().children(FolderStore.ROOT)) {
                if (folder.name.equals(category) || folder.name.equals("other-" + category)) {
                    folders.delete(folder.id);
                }
            }
        } finally {
            super.tearDown();
        }
    }

    public void testSearchMatchesTitleOrBodyAndTreatsWildcardsLiterally() {
        Uri title = insert("TitleNeedle", "other", category, 10, 10);
        Uri body = insert("Body note", "literal 100% and A_B with C\\D, O'Brien", category, 20, 20);
        insert("Decoy", "1000 and AxB and CD", category, 30, 30);
        insert("Unrelated category", "TitleNeedle", "other-" + category, 40, 40);

        assertSearch("titleneedle", title);
        assertSearch("BODY NOTE", body);
        assertSearch("literal 100%", body);
        assertSearch("A_B", body);
        assertSearch("C\\D", body);
        assertSearch("O'Brien", body);
        assertSearch("missing", null);
        assertSearch("titleneedle", title, NoteStore.Scope.TITLE);
        assertSearch("titleneedle", null, NoteStore.Scope.BODY);
        assertSearch("A_B", body, NoteStore.Scope.BODY);
        assertSearch("A_B", null, NoteStore.Scope.TITLE);
    }

    public void testPinPrecedesSortAndDoesNotModifyTimestamp() {
        Uri newest = insert("Zebra", "Recent", category, 20, 40);
        Uri oldest = insert("Alfa", "Old", category, 10, 10);

        assertFirst(NoteStore.Order.MODIFIED, newest);
        assertFirst(NoteStore.Order.CREATED, newest);
        assertFirst(NoteStore.Order.MODIFIED_ASC, oldest);
        assertFirst(NoteStore.Order.CREATED_ASC, oldest);
        assertEquals(NoteStore.Order.MODIFIED, NoteStore.Order.fromName(null));
        assertEquals(NoteStore.Order.MODIFIED, NoteStore.Order.fromName("TITLE"));
        assertEquals(NoteStore.Order.CREATED_ASC, NoteStore.Order.fromName("CREATED_ASC"));
        assertTrue(store.setPinned(oldest, true));
        assertFirst(NoteStore.Order.MODIFIED, oldest);
        assertEquals(10L, store.read(oldest).modified);
        assertTrue(store.setPinned(oldest, false));

        NoteStore.Note note = store.read(oldest);
        assertEquals(oldest, store.save(oldest, note, note.title, "Updated body", note.category, false));
        NoteStore.Note updated = store.read(oldest);
        assertEquals(10L, updated.created);
        assertTrue(updated.modified > 10L);
        assertFirst(NoteStore.Order.MODIFIED, oldest);
    }

    public void testUpgradeFromVersionTwoPreservesNoteAndAddsDefaults() {
        RenamingDelegatingContext isolated = new RenamingDelegatingContext(context, "migration_");
        String databaseName = "note_pad.db";
        isolated.deleteDatabase(databaseName);
        try {
            try (SQLiteDatabase v2 = isolated.openOrCreateDatabase(databaseName, 0, null)) {
                v2.execSQL("CREATE TABLE notes (_id INTEGER PRIMARY KEY, title TEXT, note TEXT,"
                        + " created INTEGER, modified INTEGER)");
                v2.execSQL("INSERT INTO notes VALUES (7, 'Saved title', 'Saved body', 100, 200)");
                v2.setVersion(2);
            }
            NotePadProvider.DatabaseHelper helper = new NotePadProvider.DatabaseHelper(isolated);
            try {
                SQLiteDatabase migrated = helper.getReadableDatabase();
                assertEquals(6, migrated.getVersion());
                try (Cursor cursor = migrated.query(TABLE_NAME, null, null, null, null, null, null)) {
                    assertTrue(cursor.moveToFirst());
                    assertEquals(7, cursor.getInt(cursor.getColumnIndexOrThrow(_ID)));
                    NoteStore.Note note = new NoteStore.Note(cursor);
                    assertEquals("Saved title", note.title);
                    assertEquals("Saved body", note.body);
                    assertEquals(100L, note.created);
                    assertEquals(200L, note.modified);
                    assertEquals("", note.category);
                    assertFalse(note.pinned);
                    assertEquals("", cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NAME_FORMATTING)));
                    assertFalse(cursor.moveToNext());
                }
            } finally {
                helper.close();
            }
        } finally {
            isolated.deleteDatabase(databaseName);
        }
    }

    public void testUpgradeFromVersionThreeConvertsLegacyCategoriesToFolders() {
        RenamingDelegatingContext isolated = new RenamingDelegatingContext(context, "folder_migration_");
        String databaseName = "note_pad.db";
        isolated.deleteDatabase(databaseName);
        try {
            try (SQLiteDatabase v3 = isolated.openOrCreateDatabase(databaseName, 0, null)) {
                v3.execSQL("CREATE TABLE notes (_id INTEGER PRIMARY KEY, title TEXT, note TEXT,"
                        + " created INTEGER, modified INTEGER, category TEXT NOT NULL DEFAULT '',"
                        + " pinned INTEGER NOT NULL DEFAULT 0)");
                v3.execSQL("INSERT INTO notes VALUES (1,'First','Body',100,200,' Work ',1),"
                        + "(2,'Second','Body',300,400,'work',0),(3,'Unfiled','Body',500,600,'',0)");
                v3.setVersion(3);
            }
            NotePadProvider.DatabaseHelper helper = new NotePadProvider.DatabaseHelper(isolated);
            try {
                SQLiteDatabase migrated = helper.getReadableDatabase();
                assertEquals(6, migrated.getVersion());
                try (Cursor notes = migrated.query(TABLE_NAME, null, null, null, null, null, "_id")) {
                    assertTrue(notes.moveToFirst());
                    NoteStore.Note first = new NoteStore.Note(notes);
                    assertTrue(first.folder > FolderStore.ROOT);
                    assertTrue(first.pinned);
                    assertEquals(200L, first.modified);
                    assertTrue(notes.moveToNext());
                    assertEquals(first.folder, new NoteStore.Note(notes).folder);
                    assertTrue(notes.moveToNext());
                    assertEquals(FolderStore.ROOT, new NoteStore.Note(notes).folder);
                }
                try (Cursor folders = migrated.rawQuery("SELECT parent_id, name FROM folders", null)) {
                    assertEquals(1, folders.getCount());
                    assertTrue(folders.moveToFirst());
                    assertEquals(FolderStore.ROOT, folders.getLong(0));
                    assertEquals("Work", folders.getString(1));
                }
            } finally {
                helper.close();
            }
        } finally {
            isolated.deleteDatabase(databaseName);
        }
    }

    public void testFormattingPersistsAndFollowsAnAssistantAppend() {
        SpannableStringBuilder body = new SpannableStringBuilder("Selected text");
        int color = 0xff265bb3;
        NoteFormatting.apply(body, 0, 8, NoteFormatting.Kind.COLOR, color, false);
        String formatting = NoteFormatting.encode(body);
        Uri uri = store.save(null, null, category, body.toString(), FolderStore.ROOT, false, "", formatting);
        inserted.add(uri);
        assertEquals(formatting, store.readFormatting(uri));
        NoteStore.Note original = store.read(uri);
        ContentValues change = new ContentValues();
        change.put(COLUMN_NAME_NOTE, original.body + "\nNew line");
        assertTrue(store.applyAssistantChange(original, change));
        String updated = store.read(uri).body;
        Spanned restored = (Spanned) NoteFormatting.decode(context, updated, store.readFormatting(uri));
        ForegroundColorSpan[] colors = restored.getSpans(0, restored.length(), ForegroundColorSpan.class);
        assertEquals(1, colors.length);
        assertEquals(8, restored.getSpanEnd(colors[0]));
        assertEquals(color, colors[0].getForegroundColor());
        assertFalse(NoteFormatting.decode(context, "Rewritten text", formatting) instanceof Spanned);
    }

    public void testFolderTreeMoveRenameAndDeletePreserveNotes() {
        FolderStore folders = new FolderStore(context);
        long parent = folders.create(FolderStore.ROOT, category, 0);
        long destination = folders.create(FolderStore.ROOT, "other-" + category, 2);
        long child = folders.create(parent, "Child", 0);
        Uri uri = store.save(null, null, "Saved title", "Saved body", child, true);
        inserted.add(uri);

        assertEquals(1, folders.tree().find(child).count);
        try {
            folders.move(parent, child);
            fail("A folder cannot move inside its descendant");
        } catch (IllegalArgumentException expected) {
            assertEquals(FolderStore.ROOT, folders.tree().find(parent).parent);
        }
        folders.recolor(child, 4);
        folders.rename(child, "Renamed");
        folders.move(child, destination);
        assertEquals(destination, folders.tree().find(child).parent);
        assertEquals(4, folders.tree().find(child).color);
        assertEquals("Renamed", store.read(uri).category);
        folders.delete(destination);
        NoteStore.Note saved = store.read(uri);
        assertEquals(FolderStore.ROOT, saved.folder);
        assertEquals("", saved.category);
        assertEquals("Saved body", saved.body);
        assertTrue(saved.pinned);
        assertNull(folders.tree().find(child));
    }

    public void testImportanceTagsAndLockUpdatesArePersisted() throws Exception {
        Uri uri = insert("Private title", "Private body", category, 10, 20);
        assertTrue(store.setPriority(uri, 4));
        assertTrue(store.setTags(uri, "Android, Java"));
        assertTrue(store.setLocked(uri, true));
        NoteStore.Note note = store.read(uri);
        assertEquals(4, note.priority);
        assertEquals("Android, Java", note.tags);
        assertEquals(20L, note.modified);
        assertTrue(note.locked);
        assertFalse(store.setTags(uri, "Changed while locked"));
        assertSearch("Private title", null);
        try {
            resolver.openTypedAssetFileDescriptor(uri, "text/plain", null).close();
            fail("Locked notes cannot be read as plain-text streams");
        } catch (FileNotFoundException expected) {
            assertTrue(store.read(uri).locked);
        }
        assertTrue(store.setLocked(uri, false));
        assertTrue(store.setPriority(uri, 0));
        assertEquals(0, store.read(uri).priority);
        assertSearch("Private title", uri);
    }

    private Uri insert(String title, String body, String category, long created, long modified) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME_TITLE, title);
        values.put(COLUMN_NAME_NOTE, body);
        values.put(COLUMN_NAME_CATEGORY, category);
        values.put(COLUMN_NAME_CREATE_DATE, created);
        values.put(COLUMN_NAME_MODIFICATION_DATE, modified);
        Uri uri = resolver.insert(CONTENT_URI, values);
        inserted.add(uri);
        return uri;
    }

    private void assertSearch(String keyword, Uri expected) {
        assertSearch(keyword, expected, NoteStore.Scope.ALL);
    }

    private void assertSearch(String keyword, Uri expected, NoteStore.Scope scope) {
        try (Cursor cursor = load(keyword, NoteStore.Order.MODIFIED, scope)) {
            assertNotNull(cursor);
            assertEquals(expected == null ? 0 : 1, cursor.getCount());
            if (expected != null) {
                assertTrue(cursor.moveToFirst());
                assertEquals(expected, NoteStore.uri(cursor.getLong(cursor.getColumnIndexOrThrow(_ID))));
            }
        }
    }

    private void assertFirst(NoteStore.Order order, Uri expected) {
        try (Cursor cursor = load("", order, NoteStore.Scope.ALL)) {
            assertNotNull(cursor);
            assertEquals(2, cursor.getCount());
            assertTrue(cursor.moveToFirst());
            assertEquals(expected, NoteStore.uri(cursor.getLong(cursor.getColumnIndexOrThrow(_ID))));
        }
    }

    private Cursor load(String keyword, NoteStore.Order order, NoteStore.Scope scope) {
        AtomicReference<CursorLoader> loader = new AtomicReference<>();
        getInstrumentation().runOnMainSync(
                () -> loader.set(NoteStore.loader(context, keyword, category, order, scope)));
        return loader.get().loadInBackground();
    }
}
