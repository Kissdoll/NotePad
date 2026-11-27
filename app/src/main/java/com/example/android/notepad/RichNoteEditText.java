package com.example.android.notepad;

import android.content.Context;
import android.text.Editable;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.EditText;

public final class RichNoteEditText extends EditText {
    private int pressedCheckbox = -1;

    public RichNoteEditText(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressedCheckbox = checkboxAt(event);
                if (pressedCheckbox >= 0) return true;
                break;
            case MotionEvent.ACTION_UP:
                if (pressedCheckbox >= 0) {
                    int start = pressedCheckbox;
                    pressedCheckbox = -1;
                    if (checkboxAt(event) == start) {
                        Editable text = getText();
                        text.replace(start, start + 1, text.charAt(start) == NoteFormatting.UNCHECKED ? "☑" : "☐");
                    }
                    return true;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                if (pressedCheckbox >= 0) {
                    pressedCheckbox = -1;
                    return true;
                }
                break;
            default:
                if (pressedCheckbox >= 0) return true;
        }
        return super.onTouchEvent(event);
    }

    private int checkboxAt(MotionEvent event) {
        Layout layout = getLayout();
        if (layout == null) return -1;
        float y = event.getY() + getScrollY() - getTotalPaddingTop();
        if (y < 0 || y >= layout.getHeight()) return -1;
        int visualLine = layout.getLineForVertical((int) y);
        int start = layout.getLineStart(visualLine);
        Editable text = getText();
        if (start != NoteFormatting.lineStart(text, start) || !NoteFormatting.hasCheckbox(text, start)) return -1;
        float a = layout.getPrimaryHorizontal(start);
        float b = layout.getPrimaryHorizontal(start + 1);
        float padding = FolderDialogs.dp(getContext(), 4);
        float x = event.getX() + getScrollX() - getTotalPaddingLeft();
        return x >= Math.min(a, b) - padding && x <= Math.max(a, b) + padding ? start : -1;
    }
}
