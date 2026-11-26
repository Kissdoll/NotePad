package com.example.android.notepad;

import android.os.SystemClock;
import android.test.ActivityInstrumentationTestCase2;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public final class WorkspaceActivityTest extends ActivityInstrumentationTestCase2<NotesList> {
    public WorkspaceActivityTest() {
        super(NotesList.class);
    }

    public void testAssistantConfirmationWritesNote() {
        NotesList activity = getActivity();
        NoteStore notes = new NoteStore(activity);
        String title = "AssistantUiFixture" + System.nanoTime();
        try {
            getInstrumentation().runOnMainSync(() -> {
                activity.findViewById(R.id.tab_assistant).performClick();
                EditText input = (EditText) activity.findViewById(R.id.assistant_input);
                assertNotNull(input);
                input.setText("新建笔记：" + title + "｜测试正文");
                View send = activity.findViewById(R.id.assistant_send);
                assertNotNull(send);
                send.performClick();
            });
            Button confirmation = awaitButton(activity, R.string.assistant_confirm);
            assertTrue(notes.assistantNotes(title, true, true, 2).isEmpty());
            getInstrumentation().runOnMainSync(confirmation::performClick);
            awaitButton(activity, R.string.voice_read);
            List<NoteStore.Note> saved = notes.assistantNotes(title, true, true, 2);
            assertEquals(1, saved.size());
            assertEquals("测试正文", saved.get(0).body);
        } finally {
            for (NoteStore.Note note : notes.assistantNotes(title, true, true, 2)) {
                NoteFixture.remove(activity, NoteStore.uri(note.id));
            }
        }
    }

    private Button awaitButton(NotesList activity, int label) {
        AtomicReference<Button> match = new AtomicReference<>();
        for (int attempt = 0; attempt < 40; attempt++) {
            getInstrumentation().runOnMainSync(() -> match.set(
                    button(activity.getWindow().getDecorView(), activity.getString(label))));
            if (match.get() != null) return match.get();
            SystemClock.sleep(50);
        }
        throw new AssertionError("No button for resource " + label);
    }

    private static Button button(View view, String label) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof Button && label.contentEquals(((Button) view).getText())) return (Button) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                Button result = button(group.getChildAt(index), label);
                if (result != null) return result;
            }
        }
        return null;
    }
}
