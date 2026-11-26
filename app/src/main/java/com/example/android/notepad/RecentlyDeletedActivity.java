package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

public final class RecentlyDeletedActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTimer = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 60_000);
        }
    };
    private WorkspaceViews views;
    private NoteTrash notes;
    private DocumentStore documents;
    private LinearLayout rows;
    private Button notesTab;
    private Button docsTab;
    private String keyword = "";
    private boolean showingDocuments;

    private interface Change {
        boolean apply(long now);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            showingDocuments = state.getBoolean("documents");
            keyword = state.getString("keyword", "");
        }
        views = new WorkspaceViews(this);
        notes = new NoteTrash(this);
        documents = new DocumentStore(this);
        LinearLayout page = views.column();
        page.setBackgroundColor(new WorkspacePrefs(this).paperColor());
        LinearLayout header = views.pageHeader(R.string.recently_deleted, this::finish);
        header.addView(views.icon(R.drawable.ic_note_search, R.string.trash_search, view -> search()),
                new LinearLayout.LayoutParams(views.dp(47), views.dp(47)));
        page.addView(header);

        LinearLayout filters = views.row();
        filters.setGravity(android.view.Gravity.CENTER);
        notesTab = views.button(R.string.tab_notes, view -> {
            showingDocuments = false;
            refresh();
        });
        docsTab = views.button(R.string.tab_documents, view -> {
            showingDocuments = true;
            refresh();
        });
        filters.addView(notesTab, new LinearLayout.LayoutParams(views.dp(96), views.dp(46)));
        LinearLayout.LayoutParams docsParams = new LinearLayout.LayoutParams(views.dp(96), views.dp(46));
        docsParams.leftMargin = views.dp(5);
        filters.addView(docsTab, docsParams);
        views.append(page, filters, 4);

        LinearLayout content = views.column();
        content.setPadding(views.dp(20), views.dp(14), views.dp(20), views.dp(24));
        TextView summary = views.text(getString(R.string.trash_intro), 14, R.color.muted_ink, false);
        summary.setLineSpacing(views.dp(3), 1);
        content.addView(summary);
        rows = views.column();
        views.append(content, rows, 14);
        page.addView(views.scroll(content), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTimer.run();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshTimer);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("documents", showingDocuments);
        state.putString("keyword", keyword);
        super.onSaveInstanceState(state);
    }

    private void refresh() {
        long now = System.currentTimeMillis();
        notes.prune(now);
        documents.prune(now);
        styleTab(notesTab, !showingDocuments);
        styleTab(docsTab, showingDocuments);
        rows.removeAllViews();
        if (showingDocuments) {
            for (DocumentStore.Entry document : documents.entries(true, now)) {
                if (!matches(document.name)) continue;
                row(document.name, "", document.deletedAt, now, true,
                        date -> documents.restore(document, date), date -> documents.remove(document, date));
            }
        } else {
            for (NoteTrash.Entry note : notes.entries(now)) {
                String title = note.locked ? getString(R.string.locked_note)
                        : TextUtils.isEmpty(note.title) ? getString(R.string.untitled) : note.title;
                if (!matches(title)) continue;
                row(title, note.locked ? "" : note.preview, note.deletedAt, now, false,
                        date -> notes.restore(note, date), date -> notes.remove(note, date));
            }
        }
        if (rows.getChildCount() == 0) {
            LinearLayout placeholder = views.empty(NoteIcons.Icon.DELETE,
                    keyword.isEmpty() ? R.string.trash_empty : R.string.empty_results);
            views.append(rows, placeholder, 70);
        }
    }

    private boolean matches(String title) {
        return title.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
    }

    private void styleTab(Button tab, boolean checked) {
        tab.setBackgroundResource(checked ? R.drawable.note_button_primary : R.drawable.note_button_soft);
        tab.setTextColor(views.color(checked ? R.color.surface : R.color.accent));
        tab.setSelected(checked);
    }

    private void row(String name, String preview, long deleted, long now, boolean document, Change restore, Change forget) {
        LinearLayout card = views.card();
        TextView title = views.text(name, 18, R.color.ink, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(title);
        if (!TextUtils.isEmpty(preview)) {
            TextView snippet = views.text(preview, 14, R.color.muted_ink, false);
            snippet.setMaxLines(2);
            snippet.setEllipsize(TextUtils.TruncateAt.END);
            views.append(card, snippet, 4);
        }
        LinearLayout metadata = views.row();
        CharSequence date = DateFormat.format(getString(R.string.note_date_pattern), deleted);
        TextView when = views.text(getString(R.string.trash_deleted_date, date), 12, R.color.muted_ink, false);
        metadata.addView(when, new LinearLayout.LayoutParams(0, -2, 1));
        TextView remaining = views.text(getString(R.string.trash_days_left, NoteTrash.daysLeft(deleted, now)),
                12, R.color.accent, true);
        metadata.addView(remaining);
        views.append(card, metadata, 10);
        card.setOnClickListener(view -> actions(name, document, restore, forget));
        views.append(rows, card, 9);
    }

    private void actions(String name, boolean document, Change restore, Change forget) {
        String[] items = {getString(R.string.trash_restore), getString(R.string.trash_forget)};
        new AlertDialog.Builder(this).setTitle(name).setItems(items, (dialog, which) -> {
            if (which == 0) {
                apply(restore, R.string.trash_restored);
            } else {
                new AlertDialog.Builder(this).setTitle(R.string.trash_forget)
                        .setMessage(document ? R.string.trash_remove_document : R.string.trash_remove_note)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.trash_forget, (confirm, button) -> apply(forget, R.string.trash_removed))
                        .show();
            }
        }).show();
    }

    private void apply(Change action, int success) {
        FolderDialogs.attempt(this, () -> {
            boolean changed = action.apply(System.currentTimeMillis());
            FolderDialogs.feedback(this, changed ? success : R.string.trash_gone);
            refresh();
        });
    }

    private void search() {
        FolderDialogs.text(this, R.string.trash_search, R.string.trash_search_hint, keyword, 160, value -> {
            keyword = value;
            refresh();
        });
    }
}
