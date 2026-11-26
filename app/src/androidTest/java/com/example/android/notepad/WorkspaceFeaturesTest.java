package com.example.android.notepad;

import android.content.Context;
import android.net.Uri;
import android.test.InstrumentationTestCase;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class WorkspaceFeaturesTest extends InstrumentationTestCase {
    private final List<Uri> cleanupNotes = new ArrayList<>();
    private TaskStore tasks;
    private NoteStore notes;
    private AssistantEngine assistant;
    private String unique;

    @Override
    protected void setUp() throws Exception {
        super.setUp();
        Context context = getInstrumentation().getTargetContext();
        notes = new NoteStore(context);
        tasks = TaskStore.get(context);
        assistant = new AssistantEngine(notes, new FolderStore(context), tasks);
        unique = "WorkspaceTest" + System.nanoTime();
    }

    @Override
    protected void tearDown() throws Exception {
        try {
            for (Uri uri : cleanupNotes) NoteFixture.remove(getInstrumentation().getTargetContext(), uri);
            for (TaskStore.Task task : tasks.tasks(true)) {
                if (task.title.startsWith(unique)) tasks.delete(task);
            }
        } finally {
            super.tearDown();
        }
    }

    public void testLocalTaskIsOnlySavedAfterConfirmationAndCanBeCompleted() {
        AssistantEngine.Reply proposal = assistant.answer("添加待办：" + unique, null);
        assertNotNull(proposal.change);
        assertNull(task(unique));
        proposal.change.execute();
        TaskStore.Task created = task(unique);
        assertNotNull(created);
        assertFalse(created.done);
        assertTrue(assistant.answer("分析待办", null).text.contains(unique));
        assertTrue(tasks.complete(created, true));
        assertTrue(task(unique).done);
        assertFalse(assistant.answer("分析待办", null).text.contains(unique));
    }

    public void testNoteOperationsRequireConfirmationAndDetectConcurrentChanges() {
        AssistantEngine.Reply proposal = assistant.answer("新建笔记：" + unique + "｜本地测试正文", null);
        assertNotNull(proposal.change);
        assertTrue(notes.assistantNotes(unique, true, true, 2).isEmpty());
        proposal.change.execute();
        NoteStore.Note saved = notes.assistantNotes(unique, true, true, 2).get(0);
        Uri uri = NoteStore.uri(saved.id);
        cleanupNotes.add(uri);
        assertEquals("本地测试正文", saved.body);

        AssistantEngine.Reply pin = assistant.answer("请帮我置顶笔记《" + unique + "》", null);
        assertNotNull(pin.change);
        assertFalse(notes.read(uri).pinned);
        pin.change.execute();
        assertTrue(notes.read(uri).pinned);

        AssistantEngine.Reply rename = assistant.answer("把笔记《" + unique + "》重命名为《新标题》", null);
        assertNotNull(rename.change);
        assertTrue(notes.setPinned(uri, false));
        rename.change.execute();
        assertEquals(unique, notes.read(uri).title);

        AssistantEngine.Reply append = assistant.answer("给笔记《" + unique + "》追加：补充文字", null);
        assertNotNull(append.change);
        append.change.execute();
        assertEquals("本地测试正文\n补充文字", notes.read(uri).body);
    }

    public void testLockedNoteIsExcludedFromSearchActionsAndCloudContext() {
        Uri uri = notes.save(null, null, unique, "locked private fixture", FolderStore.ROOT, false);
        cleanupNotes.add(uri);
        assertTrue(notes.setLocked(uri, true));
        assertNull(assistant.answer("查找笔记 " + unique, null).open);
        assertNull(assistant.answer("删除笔记 " + unique, null).change);

        AtomicBoolean called = new AtomicBoolean(false);
        AssistantEngine.Reply result = assistant.answer("总结笔记", (question, visibleNotes, taskSample) -> {
            assertTrue(taskSample.isEmpty());
            for (NoteStore.Note note : visibleNotes) assertFalse(note.title.equals(unique));
            called.set(true);
            return "已检查样本";
        });
        assertTrue(called.get());
        assertEquals("已检查样本", result.text);
    }

    private TaskStore.Task task(String title) {
        for (TaskStore.Task entry : tasks.tasks(true)) {
            if (entry.title.equals(title)) return entry;
        }
        return null;
    }
}
