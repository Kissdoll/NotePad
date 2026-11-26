package com.example.android.notepad;

import android.content.Context;
import android.database.Cursor;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CursorAdapter;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.Set;

final class NoteCardsAdapter extends CursorAdapter {
    private final LayoutInflater inflater;
    private final NoteSwipeActions swipeActions;
    private final WorkspacePrefs prefs;
    private long revealedId = -1;
    private boolean importance;
    private Set<Long> checked;

    NoteCardsAdapter(Context context, NoteSwipeActions swipeActions) {
        super(context, null, 0);
        inflater = LayoutInflater.from(context);
        this.swipeActions = swipeActions;
        prefs = new WorkspacePrefs(context);
    }

    void reveal(long id, boolean showImportance) {
        if (id == revealedId && showImportance == importance) {
            closeActions();
            return;
        }
        revealedId = id;
        importance = showImportance;
        notifyDataSetChanged();
    }

    void select(Set<Long> selected) {
        checked = selected;
        if (selected != null) revealedId = -1;
        notifyDataSetChanged();
    }

    boolean closeActions() {
        if (revealedId < 0) {
            return false;
        }
        revealedId = -1;
        notifyDataSetChanged();
        return true;
    }

    @Override
    public View newView(Context context, Cursor cursor, ViewGroup parent) {
        View view = inflater.inflate(R.layout.noteslist_item, parent, false);
        view.setTag(new Card(view));
        return view;
    }

    @Override
    public void bindView(View view, Context context, Cursor cursor) {
        Card card = (Card) view.getTag();
        NoteStore.Note note = new NoteStore.Note(cursor);
        view.setTranslationX(0f);
        boolean selected = checked != null && checked.contains(note.id);
        card.check.setVisibility(checked == null ? View.GONE : View.VISIBLE);
        card.check.setChecked(selected);
        card.content.setBackgroundResource(note.pinned ? R.drawable.note_card_pinned
                : selected ? R.drawable.note_card_checked : prefs.cardSkin() ? R.drawable.note_card_skin : R.drawable.note_card);
        card.title.setText(note.locked ? context.getString(R.string.locked_note)
                : note.title.trim().isEmpty() ? context.getString(R.string.untitled) : note.title);
        String preview = note.locked ? context.getString(R.string.locked_note_hint) : note.body.trim();
        setOptionalText(card.preview, preview);
        setOptionalText(card.category, note.locked ? "" : note.category);
        setOptionalText(card.tags, note.locked || note.tags.isEmpty() ? "" : "# " + note.tags);
        setOptionalText(card.priority, note.priority > 0 ? context.getString(R.string.priority_level, note.priority) : "");
        card.updated.setText(note.formatUpdated(context));

        boolean revealed = swipeActions != null && revealedId == note.id;
        card.content.setVisibility(revealed ? View.INVISIBLE : View.VISIBLE);
        card.actions.setVisibility(revealed ? View.VISIBLE : View.GONE);
        card.actions.removeAllViews();
        if (revealed) {
            swipeActions.bind(card.actions, note, importance);
        }
    }

    private static void setOptionalText(TextView view, String text) {
        view.setText(text);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static final class Card {
        final CheckBox check;
        final View content;
        final FrameLayout actions;
        final TextView title;
        final TextView preview;
        final TextView category;
        final TextView priority;
        final TextView tags;
        final TextView updated;

        Card(View root) {
            check = (CheckBox) root.findViewById(R.id.note_card_check);
            content = root.findViewById(R.id.note_card_content);
            actions = (FrameLayout) root.findViewById(R.id.note_card_actions);
            title = (TextView) root.findViewById(R.id.card_title);
            preview = (TextView) root.findViewById(R.id.card_preview);
            category = (TextView) root.findViewById(R.id.card_category);
            priority = (TextView) root.findViewById(R.id.card_priority);
            tags = (TextView) root.findViewById(R.id.card_tags);
            updated = (TextView) root.findViewById(R.id.card_updated);
        }
    }
}
