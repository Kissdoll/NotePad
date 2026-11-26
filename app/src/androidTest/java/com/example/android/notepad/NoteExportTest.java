package com.example.android.notepad;

import android.content.ContentValues;
import android.net.Uri;
import android.test.InstrumentationTestCase;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static com.example.android.notepad.NotePad.Notes.COLUMN_NAME_PINNED;

public final class NoteExportTest extends InstrumentationTestCase {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private final List<Uri> inserted = new ArrayList<>();
    private NoteStore store;

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        store = new NoteStore(getInstrumentation().getTargetContext());
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            for (Uri note : inserted) NoteFixture.remove(getInstrumentation().getTargetContext(), note);
        } finally {
            super.tearDown();
        }
    }

    public void testSelectionReadsInOrderAndIgnoresChangedIdentities() {
        NoteStore.Note first = insert("Selected first", "Body A");
        NoteStore.Note second = insert("Selected second", "Body B");
        long[] references = NoteStore.references(Arrays.asList(second, first));
        assertEquals(second.id, store.readSelected(references).get(0).id);
        references[3]++;
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME_PINNED, 1);
        assertEquals(1, store.updateSelected(references, values, false));
        assertTrue(store.read(NoteStore.uri(second.id)).pinned);
        assertFalse(store.read(NoteStore.uri(first.id)).pinned);
    }

    public void testAllThreeFormatsPreserveUnicodeAndSeparateSelectedNotes() throws Exception {
        NoteStore.Note first = insert("项目 [A] & <B>", "正文 🌿\n\t第二行");
        NoteStore.Note second = insert("后续工作", "");
        List<NoteStore.Note> notes = Arrays.asList(first, second);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        NoteExport.write(output, NoteExport.Format.TEXT, notes, "无标题");
        assertEquals("项目 [A] & <B>\n\n正文 🌿\n\t第二行\n\n\n后续工作\n", output.toString("UTF-8"));

        output.reset();
        NoteExport.write(output, NoteExport.Format.MARKDOWN, notes, "无标题");
        assertEquals("# 项目 \\[A\\] \\& \\<B\\>\n\n正文 🌿\n\t第二行\n\n---\n\n# 后续工作\n",
                output.toString("UTF-8"));

        output.reset();
        NoteExport.write(output, NoteExport.Format.WORD, notes, "无标题");
        List<String> parts = new ArrayList<>();
        String main = null;
        try (ZipInputStream archive = new ZipInputStream(new ByteArrayInputStream(output.toByteArray()))) {
            ZipEntry entry;
            while ((entry = archive.getNextEntry()) != null) {
                parts.add(entry.getName());
                if ("word/document.xml".equals(entry.getName())) {
                    ByteArrayOutputStream xml = new ByteArrayOutputStream();
                    byte[] bytes = new byte[256];
                    for (int size; (size = archive.read(bytes)) != -1;) xml.write(bytes, 0, size);
                    main = new String(xml.toByteArray(), UTF8);
                }
            }
        }
        assertEquals(Arrays.asList("[Content_Types].xml", "_rels/.rels", "word/document.xml"), parts);
        assertNotNull(main);
        assertTrue(main.contains("项目 [A] &amp; &lt;B&gt;"));
        assertTrue(main.contains("正文") && main.contains("后续工作") && main.contains("w:tab"));
        assertTrue(main.contains("pageBreakBefore"));
        android.util.Xml.parse(main, new org.xml.sax.helpers.DefaultHandler());
    }

    private NoteStore.Note insert(String title, String body) {
        Uri uri = store.save(null, null, title, body, FolderStore.ROOT, false);
        inserted.add(uri);
        return store.read(uri);
    }
}
