package com.example.android.notepad;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ListView;

public final class NoteSwipeList extends ListView {
    interface OnNoteSwipe {
        void reveal(long id, boolean right);
    }

    private final int slop;
    private final int threshold;
    private OnNoteSwipe listener;
    private float startX;
    private float startY;
    private long noteId = INVALID_ROW_ID;
    private View row;
    private boolean dragging;
    private boolean scroll;

    public NoteSwipeList(Context context, AttributeSet attrs) {
        super(context, attrs);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        threshold = FolderDialogs.dp(context, 42);
    }

    void setOnNoteSwipe(OnNoteSwipe listener) {
        this.listener = listener;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            reset();
            startX = event.getX();
            startY = event.getY();
            int position = pointToPosition((int) startX, (int) startY);
            if (position != INVALID_POSITION) {
                row = getChildAt(position - getFirstVisiblePosition());
                noteId = getItemIdAtPosition(position);
            }
        } else if (action == MotionEvent.ACTION_MOVE && row != null && !scroll && listener != null) {
            float dx = event.getX() - startX;
            float dy = event.getY() - startY;
            if (!dragging && Math.abs(dy) > slop && Math.abs(dy) >= Math.abs(dx)) {
                scroll = true;
            }
            if (!scroll && !dragging && Math.abs(dx) > slop && Math.abs(dx) > 1.3f * Math.abs(dy)) {
                dragging = true;
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (dragging) {
                float limit = FolderDialogs.dp(getContext(), 28);
                row.setTranslationX(Math.max(-limit, Math.min(limit, dx * 0.32f)));
                return true;
            }
        } else if (action == MotionEvent.ACTION_POINTER_DOWN && dragging) {
            reset();
            return true;
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            scroll = true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) {
                float dx = event.getX() - startX;
                long id = noteId;
                boolean reveal = action == MotionEvent.ACTION_UP && Math.abs(dx) >= threshold;
                reset();
                if (reveal) {
                    listener.reveal(id, dx > 0);
                }
                return true;
            }
            reset();
        }
        return super.dispatchTouchEvent(event);
    }

    private void reset() {
        if (row != null) {
            row.setTranslationX(0f);
        }
        row = null;
        noteId = INVALID_ROW_ID;
        dragging = false;
        scroll = false;
    }
}
