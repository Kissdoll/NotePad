package com.example.android.notepad;

import android.text.Editable;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.TextWatcher;
import android.text.style.ImageSpan;
import android.view.View;
import android.widget.EditText;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.example.android.notepad.NoteFormatting.Kind;
import static com.example.android.notepad.NoteFormatting.lineEnd;
import static com.example.android.notepad.NoteFormatting.lineStart;

final class NoteBodyEditor {
    private static final int HISTORY_LIMIT = 24;
    private static final Pattern LIST_PREFIX = Pattern.compile("^(?:•|[0-9]+[.]|[a-z]+[.]) ");
    static final String PHOTO_SLOT = "［插入图片］";

    final EditText input;
    private final EditText title;
    private final View undoButton;
    private final View redoButton;
    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final Deque<Snapshot> redo = new ArrayDeque<>();
    private boolean restoring;
    private boolean changing;

    NoteBodyEditor(EditText title, EditText input, View undoButton, View redoButton) {
        this.title = title;
        this.input = input;
        this.undoButton = undoButton;
        this.redoButton = redoButton;
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {
                if (!changing && !restoring) remember();
            }

            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable text) {}
        };
        title.addTextChangedListener(watcher);
        input.addTextChangedListener(watcher);
        undoButton.setOnClickListener(view -> history(undo, redo));
        redoButton.setOnClickListener(view -> history(redo, undo));
        syncHistory();
    }

    int start() {
        int a = input.getSelectionStart();
        int b = input.getSelectionEnd();
        return a < 0 || b < 0 ? input.length() : Math.min(a, b);
    }

    int end() {
        int a = input.getSelectionStart();
        int b = input.getSelectionEnd();
        return a < 0 || b < 0 ? input.length() : Math.max(a, b);
    }

    CharSequence selectionOrBody() {
        return start() == end() ? input.getText() : input.getText().subSequence(start(), end());
    }

    void apply(Kind kind, Object value, boolean toggle) {
        edit(() -> NoteFormatting.apply(input.getText(), start(), end(), kind, value, toggle));
    }

    void insert(CharSequence value) {
        replace(start(), end(), value);
    }

    void replace(int start, int end, CharSequence value) {
        edit(() -> {
            Editable text = input.getText();
            text.replace(start, end, value);
            input.setSelection(Math.min(start + value.length(), text.length()));
        });
    }

    void styled(String prefix, String suffix, Kind kind, Object value) {
        edit(() -> {
            Editable text = input.getText();
            int start = start();
            int end = end();
            text.insert(end, suffix);
            text.insert(start, prefix);
            int insideStart = start + prefix.length();
            int insideEnd = end + prefix.length();
            NoteFormatting.apply(text, insideStart, insideEnd, kind, value, true);
            input.setSelection(insideStart, insideEnd);
        });
    }

    void insertDivider(String divider) {
        insertBlock(lineEnd(input.getText(), end()), divider);
    }

    void insertTemplate(String heading, String sections) {
        int end = lineEnd(input.getText(), end());
        edit(() -> {
            Editable text = input.getText();
            String before = end > 0 && text.charAt(end - 1) != '\n' ? "\n" : "";
            String block = before + heading + "\n" + PHOTO_SLOT + "\n\n" + sections + "\n";
            text.insert(end, block);
            int start = end + before.length();
            NoteFormatting.apply(text, start, start + heading.length(), Kind.BOLD, 1, false);
            NoteFormatting.apply(text, start, start + heading.length(), Kind.SIZE, 22, false);
            int slot = start + heading.length() + 1;
            input.setSelection(slot, slot + PHOTO_SLOT.length());
        });
    }

    private void insertBlock(int at, String block) {
        Editable text = input.getText();
        String before = at > 0 && text.charAt(at - 1) != '\n' ? "\n" : "";
        String after = at < text.length() && text.charAt(at) == '\n' ? "" : "\n";
        replace(at, at, before + block + after);
    }

    boolean addPhoto(String name, int start, int end) {
        ImageSpan image = NoteImages.span(input.getContext(), name);
        if (image == null) return false;
        Editable text = input.getText();
        start = Math.min(start, text.length());
        end = Math.min(end, text.length());
        boolean slot = PHOTO_SLOT.contentEquals(text.subSequence(start, end));
        int position = slot ? start : lineEnd(text, end);
        String before = position > 0 && text.charAt(position - 1) != '\n' ? "\n" : "";
        int afterPosition = slot ? end : position;
        String after = afterPosition < text.length() && text.charAt(afterPosition) == '\n' ? "" : "\n";
        SpannableStringBuilder content = new SpannableStringBuilder(before + NoteFormatting.IMAGE + after);
        content.setSpan(image, before.length(), before.length() + NoteFormatting.IMAGE.length(),
                Editable.SPAN_EXCLUSIVE_EXCLUSIVE);
        replace(position, afterPosition, content);
        return true;
    }

    void checkbox() {
        Editable text = input.getText();
        int position = start();
        int line = lineStart(text, position);
        edit(() -> {
            boolean checkedLine = NoteFormatting.hasCheckbox(text, line);
            if (checkedLine) {
                text.delete(line, line + 2);
            } else {
                text.insert(line, "☐ ");
                input.setSelection(position + 2);
                return;
            }
            input.setSelection(Math.max(line, position - 2));
        });
    }

    void align(Layout.Alignment alignment) {
        Editable text = input.getText();
        int start = lineStart(text, start());
        int end = selectedLineEnd(text);
        if (end < text.length()) end++;
        final int paragraphEnd = end;
        edit(() -> NoteFormatting.apply(text, start, paragraphEnd, Kind.ALIGN, alignment.name(), false));
    }

    void list(int type) {
        Editable text = input.getText();
        int first = lineStart(text, start());
        int last = selectedLineEnd(text);
        edit(() -> {
            int line = first;
            int limit = last;
            int index = 0;
            do {
                int end = lineEnd(text, line);
                Matcher matcher = LIST_PREFIX.matcher(text.subSequence(line, end));
                int existing = NoteFormatting.hasCheckbox(text, line) ? 2 : matcher.find() ? matcher.end() : 0;
                String prefix = type == 0 ? "• " : (type == 1 ? Integer.toString(index + 1) : letters(index)) + ". ";
                text.replace(line, line + existing, prefix);
                int shift = prefix.length() - existing;
                limit += shift;
                line = end + shift + 1;
                index++;
            } while (line <= limit);
            input.setSelection(Math.min(text.length(), limit));
        });
    }

    private int selectedLineEnd(CharSequence text) {
        int end = end();
        if (end > start() && text.charAt(end - 1) == '\n') end--;
        return lineEnd(text, end);
    }

    private static String letters(int index) {
        StringBuilder label = new StringBuilder();
        do {
            label.insert(0, (char) ('a' + index % 26));
            index = index / 26 - 1;
        } while (index >= 0);
        return label.toString();
    }

    private void edit(Runnable operation) {
        remember();
        changing = true;
        try {
            operation.run();
        } finally {
            changing = false;
        }
    }

    private void remember() {
        undo.push(new Snapshot(title, input));
        if (undo.size() > HISTORY_LIMIT) undo.removeLast();
        redo.clear();
        syncHistory();
    }

    private void history(Deque<Snapshot> source, Deque<Snapshot> target) {
        if (source.isEmpty()) return;
        target.push(new Snapshot(title, input));
        Snapshot snapshot = source.pop();
        restoring = true;
        try {
            title.setText(snapshot.title);
            input.setText(snapshot.body);
            input.setSelection(snapshot.start, snapshot.end);
        } finally {
            restoring = false;
            syncHistory();
        }
    }

    private void syncHistory() {
        undoButton.setEnabled(!undo.isEmpty());
        undoButton.setAlpha(undo.isEmpty() ? 0.38f : 1f);
        redoButton.setEnabled(!redo.isEmpty());
        redoButton.setAlpha(redo.isEmpty() ? 0.38f : 1f);
    }

    private static final class Snapshot {
        final String title;
        final SpannableStringBuilder body;
        final int start;
        final int end;

        Snapshot(EditText title, EditText input) {
            this.title = title.getText().toString();
            body = new SpannableStringBuilder(input.getText());
            start = Math.max(0, input.getSelectionStart());
            end = Math.max(0, input.getSelectionEnd());
        }
    }
}
