package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

final class DocumentsPage {
    private static final int IMPORT = 61;
    private static final ExecutorService IMPORTS = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final DocumentStore store;
    private final WorkspaceViews views;
    private final LinearLayout root;
    private final LinearLayout types;
    private final LinearLayout rows;
    private final TextView count;
    private final LinearLayout empty;
    private final Button clear;
    private DocumentStore.Kind filter;
    private String keyword = "";
    private boolean oldest;
    private boolean active;

    private final ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            if (active) refresh();
        }
    };

    DocumentsPage(Activity activity, DocumentStore store) {
        this.activity = activity;
        this.store = store;
        views = new WorkspaceViews(activity);
        root = views.column();
        count = views.text("", 13, R.color.muted_ink, false);
        LinearLayout heading = views.heading(R.string.tab_documents, count, NoteIcons.Icon.DOCUMENT);
        addHeaderButton(heading, views.icon(R.drawable.ic_note_sort, R.string.documents_sort, view -> sort()));
        addHeaderButton(heading, views.icon(R.drawable.ic_note_search, R.string.documents_search, view -> search()));
        root.addView(heading);

        HorizontalScrollView filters = new HorizontalScrollView(activity);
        filters.setHorizontalScrollBarEnabled(false);
        types = views.row();
        types.setPadding(views.dp(20), 0, views.dp(12), 0);
        filters.addView(types);
        root.addView(filters, new LinearLayout.LayoutParams(-1, -2));
        clear = views.button(R.string.documents_clear_search, view -> {
            keyword = "";
            refresh();
        });
        LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(-2, -2);
        clearParams.leftMargin = views.dp(20);
        root.addView(clear, clearParams);

        FrameLayout body = new FrameLayout(activity);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        rows = views.column();
        rows.setPadding(views.dp(20), views.dp(12), views.dp(20), views.dp(96));
        body.addView(views.scroll(rows), new FrameLayout.LayoutParams(-1, -1));
        empty = views.empty(NoteIcons.Icon.DOCUMENT, R.string.documents_empty);
        empty.setPadding(views.dp(24), 0, views.dp(24), 0);
        TextView hint = views.text(activity.getString(R.string.documents_empty_help), 14, R.color.muted_ink, false);
        hint.setGravity(Gravity.CENTER);
        views.append(empty, hint, 8);
        body.addView(empty, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        ImageButton add = views.icon(R.drawable.ic_note_add, R.string.documents_add, view -> add());
        add.setBackgroundResource(R.drawable.note_fab);
        FrameLayout.LayoutParams fab = new FrameLayout.LayoutParams(views.dp(58), views.dp(58), Gravity.RIGHT | Gravity.BOTTOM);
        fab.setMargins(0, 0, views.dp(22), views.dp(18));
        body.addView(add, fab);
        activity.getContentResolver().registerContentObserver(DocumentStore.CHANGES, false, observer);
    }

    View root() { return root; }

    void active(boolean value) {
        active = value;
        if (active) refresh();
    }

    void destroy() {
        activity.getContentResolver().unregisterContentObserver(observer);
    }

    private void addHeaderButton(LinearLayout heading, View button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(views.dp(48), views.dp(48));
        params.leftMargin = views.dp(8);
        heading.addView(button, params);
    }

    private void refresh() {
        List<DocumentStore.Entry> all = store.entries(false, System.currentTimeMillis());
        count.setText(activity.getString(R.string.documents_count, all.size()));
        if (oldest) Collections.reverse(all);
        types.removeAllViews();
        chip(null, activity.getString(R.string.all_notes));
        for (DocumentStore.Kind kind : DocumentStore.Kind.values()) {
            if (kind != DocumentStore.Kind.OTHER) chip(kind, kind.label);
        }
        clear.setVisibility(keyword.isEmpty() ? View.GONE : View.VISIBLE);
        String search = keyword.toLowerCase(Locale.ROOT);
        rows.removeAllViews();
        String day = null;
        int matches = 0;
        for (DocumentStore.Entry document : all) {
            if ((filter != null && filter != document.kind()) || !document.name.toLowerCase(Locale.ROOT).contains(search)) continue;
            String date = DateFormat.format(activity.getString(R.string.doc_date), document.added).toString();
            if (!date.equals(day)) {
                day = date;
                views.append(rows, views.text(date, 14, R.color.muted_ink, true), matches == 0 ? 0 : 12);
            }
            views.append(rows, row(document), 7);
            matches++;
        }
        empty.setVisibility(matches == 0 ? View.VISIBLE : View.GONE);
        ((TextView) empty.getChildAt(1)).setText(filter == null && keyword.isEmpty()
                ? R.string.documents_empty : R.string.empty_results);
        empty.getChildAt(2).setVisibility(all.isEmpty() && filter == null && keyword.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void chip(DocumentStore.Kind kind, String label) {
        Button button = views.button(R.string.all_notes, view -> {
            filter = kind;
            refresh();
        });
        button.setText(label);
        button.setTextColor(views.color(filter == kind ? R.color.accent : R.color.muted_ink));
        button.setBackgroundResource(filter == kind ? R.drawable.note_button_soft : android.R.color.transparent);
        button.setSelected(filter == kind);
        types.addView(button, new LinearLayout.LayoutParams(-2, views.dp(45)));
    }

    private View row(DocumentStore.Entry entry) {
        LinearLayout row = views.row();
        row.setBackgroundResource(R.drawable.note_surface);
        row.setPadding(views.dp(13), views.dp(10), views.dp(8), views.dp(10));
        DocumentStore.Kind kind = entry.kind();
        TextView icon = views.text(kind.mark, 18, R.color.ink, true);
        icon.setGravity(Gravity.CENTER);
        icon.setTextColor(kind.color);
        icon.setBackgroundDrawable(FolderSidebar.rounded((kind.color & 0x00FFFFFF) | 0x18000000, views.dp(11)));
        row.addView(icon, new LinearLayout.LayoutParams(views.dp(42), views.dp(47)));
        LinearLayout summary = views.column();
        TextView name = views.text(entry.name, 17, R.color.ink, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        summary.addView(name);
        String time = DateFormat.format(activity.getString(R.string.doc_time), entry.added).toString();
        String size = entry.size < 0 ? "" : "  ·  " + Formatter.formatShortFileSize(activity, entry.size);
        views.append(summary, views.text(time + size, 13, R.color.muted_ink, false), 3);
        LinearLayout.LayoutParams fill = new LinearLayout.LayoutParams(0, -2, 1);
        fill.leftMargin = views.dp(11);
        row.addView(summary, fill);
        TextView more = views.text("⋯", 24, R.color.accent, true);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription(activity.getString(R.string.more_actions));
        more.setOnClickListener(view -> actions(entry));
        row.addView(more, new LinearLayout.LayoutParams(views.dp(43), views.dp(48)));
        row.setOnClickListener(view -> DocumentViewerActivity.open(activity, entry));
        row.setOnLongClickListener(view -> {
            actions(entry);
            return true;
        });
        return row;
    }

    private void actions(DocumentStore.Entry entry) {
        String[] labels = {activity.getString(R.string.document_open_external), activity.getString(R.string.document_discard)};
        new AlertDialog.Builder(activity).setTitle(entry.name).setItems(labels, (dialog, which) -> {
            if (which == 0) {
                DocumentViewerActivity.external(activity, entry.uri, entry.mime);
            } else {
                new AlertDialog.Builder(activity).setTitle(R.string.document_discard)
                        .setMessage(R.string.document_discard_message).setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.remove_note, (confirm, button) ->
                                FolderDialogs.attempt(activity, () -> {
                                    store.discard(entry, System.currentTimeMillis());
                                    refresh();
                                })).show();
            }
        }).show();
    }

    private void sort() {
        String[] options = {activity.getString(R.string.documents_sort_newest), activity.getString(R.string.documents_sort_oldest)};
        new AlertDialog.Builder(activity).setTitle(R.string.documents_sort)
                .setSingleChoiceItems(options, oldest ? 1 : 0, (dialog, which) -> {
                    oldest = which == 1;
                    refresh();
                    dialog.dismiss();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void search() {
        FolderDialogs.text(activity, R.string.documents_search, R.string.documents_search_hint, keyword, 160, value -> {
            keyword = value;
            refresh();
        });
    }

    private void add() {
        if (Build.VERSION.SDK_INT < 19) {
            FolderDialogs.feedback(activity, R.string.no_file_picker);
            return;
        }
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            activity.startActivityForResult(pick, IMPORT);
        } catch (ActivityNotFoundException error) {
            FolderDialogs.feedback(activity, R.string.no_file_picker);
        }
    }

    boolean result(int request, int result, Intent data) {
        if (request != IMPORT) return false;
        if (result != Activity.RESULT_OK || data == null) return true;
        Set<Uri> files = new LinkedHashSet<>();
        if (data.getData() != null) files.add(data.getData());
        ClipData batch = data.getClipData();
        if (batch != null) {
            for (int index = 0; index < batch.getItemCount(); index++) {
                Uri uri = batch.getItemAt(index).getUri();
                if (uri != null) files.add(uri);
            }
        }
        for (Uri file : files) DocumentStore.keepReadAccess(activity, file, data.getFlags());
        IMPORTS.execute(() -> {
            int saved = 0;
            for (Uri file : files) {
                try {
                    store.remember(file, null);
                    saved++;
                } catch (RuntimeException ignored) {}
            }
            int count = saved;
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !files.isEmpty()) {
                    android.widget.Toast.makeText(activity, count == 0 ? activity.getString(R.string.save_failed)
                            : activity.getString(R.string.documents_added, count), android.widget.Toast.LENGTH_SHORT).show();
                }
            });
        });
        return true;
    }
}
