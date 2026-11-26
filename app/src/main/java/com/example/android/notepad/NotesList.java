/*
 * Copyright (C) 2007 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import android.app.Activity;
import android.app.Dialog;
import android.app.LoaderManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.Loader;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.LinearLayout;

import java.util.Collections;
import android.widget.TextView;

public class NotesList extends Activity implements LoaderManager.LoaderCallbacks<Cursor> {
    private static final int NOTES_LOADER = 1;
    private static final int PICK_FROM_SEARCH = 2;
    private static final String STATE_FOLDER = "folder";
    private static final String STATE_DRAWER = "drawer";

    private NoteStore store;
    private NoteCardsAdapter cards;
    private FolderStore folders;
    private FolderSidebar sidebar;
    private View folderButton;
    private ImageView folderIcon;
    private TextView folderTitle;
    private TextView count;
    private View empty;
    private TextView emptyTitle;
    private TextView emptyHint;
    private NoteSwipeList list;
    private long folder;
    private NoteSelection selection;
    private NoteStore.Order order;
    private NoteWorkspace workspace;
    private WorkspacePrefs prefs;
    private boolean hideLocked;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.notes_list);
        store = new NoteStore(this);
        prefs = new WorkspacePrefs(this);
        hideLocked = prefs.hideLocked();
        folders = new FolderStore(this);
        folder = state == null ? FolderStore.ALL : state.getLong(STATE_FOLDER, FolderStore.ALL);
        order = prefs.noteOrder();
        folderButton = findViewById(R.id.folder_filter);
        folderIcon = (ImageView) findViewById(R.id.active_folder_icon);
        folderTitle = (TextView) findViewById(R.id.active_folder);
        count = (TextView) findViewById(R.id.note_count);
        empty = findViewById(R.id.empty_state);
        emptyTitle = (TextView) findViewById(R.id.empty_title);
        emptyHint = (TextView) findViewById(R.id.empty_hint);
        list = (NoteSwipeList) findViewById(android.R.id.list);
        sidebar = new FolderSidebar(this, folders, (FrameLayout) findViewById(R.id.notes_host),
                findViewById(R.id.workspace_root), this::chooseFolder, this::folderChanged);

        cards = new NoteCardsAdapter(this, new NoteSwipeActions(this, store, folders,
                new NoteSwipeActions.Listener() {
                    @Override public void close() { cards.closeActions(); }
                    @Override public void showImportance(long noteId) { cards.reveal(noteId, true); }
                    @Override public void changeLock(NoteStore.Note note) { selection.requestLock(Collections.singletonList(note)); }
                }));
        list.setAdapter(cards);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (selection != null && selection.isActive()) {
                selection.select(position);
            } else if (!cards.closeActions()) {
                openNote(NoteStore.uri(id));
            }
        });
        if (!picking()) {
            list.setOnNoteSwipe(cards::reveal);
            selection = new NoteSelection(this, store, folders, cards, (LinearLayout) findViewById(R.id.notes_main),
                    findViewById(R.id.notes_header), this::selectionMode);
            list.setOnItemLongClickListener((parent, view, position, id) -> {
                selection.select(position);
                return true;
            });
        }

        findViewById(R.id.new_note).setOnClickListener(view -> {
            Intent intent = new Intent(Intent.ACTION_INSERT, NotePad.Notes.CONTENT_URI, this, NoteEditor.class);
            intent.putExtra(NoteEditor.EXTRA_FOLDER, Math.max(FolderStore.ROOT, folder));
            startActivity(intent);
        });
        folderButton.setOnClickListener(view -> {
            cards.closeActions();
            sidebar.open(folder);
        });
        findViewById(R.id.order_filter).setOnClickListener(view -> showOrder());
        findViewById(R.id.open_search).setOnClickListener(view -> openSearch());
        if (picking()) {
            findViewById(R.id.workspace_tabs).setVisibility(View.GONE);
        } else {
            workspace = new NoteWorkspace(this, store, folders, state == null ? null : state.getString("workspace_tab_name"));
            if (state != null) workspace.restoreDictation(state.getBoolean("workspace_dictating"));
            selection.restore(state);
        }
        updateHeader();
        getLoaderManager().initLoader(NOTES_LOADER, null, this);
        if (state != null && state.getBoolean(STATE_DRAWER)) {
            folderButton.post(() -> sidebar.open(folder));
        }
    }

    private void reloadNotes() {
        cards.closeActions();
        getLoaderManager().restartLoader(NOTES_LOADER, null, this);
    }

    private void openSearch() {
        Intent search = new Intent(this, NotesSearch.class);
        search.putExtra(NotesSearch.EXTRA_FOLDER, folder);
        search.putExtra(NotesSearch.EXTRA_ORDER, order.name());
        String action = getIntent().getAction();
        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {
            search.setAction(action);
            startActivityForResult(search, PICK_FROM_SEARCH);
        } else {
            startActivity(search);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AssistantVoice.RECOGNIZE && workspace != null) {
            workspace.recognition(resultCode, data);
            return;
        }
        if (selection != null && selection.onActivityResult(requestCode, resultCode, data)) return;
        if (workspace != null && workspace.documentResult(requestCode, resultCode, data)) return;
        if (requestCode == PICK_FROM_SEARCH && resultCode == RESULT_OK && data != null) {
            setResult(RESULT_OK, data);
            finish();
        }
    }

    private void selectionMode(boolean active) {
        list.setOnNoteSwipe(active ? null : cards::reveal);
        updateNewNote(active);
        workspace.selecting(active);
    }

    private void updateNewNote(boolean selecting) {
        findViewById(R.id.new_note).setVisibility(selecting || folder == FolderStore.LOCKED ? View.GONE : View.VISIBLE);
    }

    private void chooseFolder(long selected) {
        folder = selected;
        updateHeader();
        reloadNotes();
    }

    private void folderChanged() {
        if (folder > 0 && folders.tree().find(folder) == null) {
            chooseFolder(FolderStore.ALL);
            return;
        }
        updateHeader();
    }

    private void updateHeader() {
        FolderStore.Folder entry = folder > 0 ? folders.tree().find(folder) : null;
        if (folder > 0 && entry == null) {
            folder = FolderStore.ALL;
        }
        String title = entry == null ? folders.name(folder) : entry.name;
        folderTitle.setText(getString(R.string.filter_label, title));
        folderButton.setContentDescription(getString(R.string.open_folders) + "，" + title);
        NoteIcons.Icon symbol = folder == FolderStore.LOCKED ? NoteIcons.Icon.LOCK
                : folder == FolderStore.ROOT ? NoteIcons.Icon.UNFILED
                : entry != null ? NoteIcons.Icon.FOLDER : NoteIcons.Icon.NOTES;
        int tint = entry != null ? FolderDialogs.color(entry.color) : getResources().getColor(R.color.accent);
        NoteIcons.show(folderIcon, symbol, tint);
    }

    private void showOrder() {
        NoteStore.Order[] options = NoteStore.Order.values();
        String[] labels = new String[options.length];
        for (int index = 0; index < options.length; index++) {
            labels[index] = getString(options[index].label);
        }
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.note_sort_sheet);
        dialog.setCanceledOnTouchOutside(true);

        ListView choices = (ListView) dialog.findViewById(R.id.sort_options);
        choices.setAdapter(new ArrayAdapter<>(this, R.layout.note_sort_option, labels));
        choices.setItemChecked(order.ordinal(), true);
        choices.setOnItemClickListener((parent, view, position, id) -> {
            order = options[position];
            prefs.noteOrder(order);
            reloadNotes();
            dialog.dismiss();
        });
        dialog.findViewById(R.id.cancel_sort).setOnClickListener(view -> dialog.dismiss());

        Window window = dialog.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setGravity(Gravity.BOTTOM);
        dialog.show();
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private boolean picking() {
        String action = getIntent().getAction();
        return Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action);
    }

    private void openNote(Uri uri) {
        if (picking()) {
            NoteStore.Note note = store.read(uri);
            if (note == null || note.locked) {
                FolderDialogs.feedback(this, note == null ? R.string.note_missing : R.string.locked_pick);
                return;
            }
            setResult(RESULT_OK, new Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            finish();
        } else {
            startActivity(new Intent(Intent.ACTION_EDIT, uri, this, NoteEditor.class));
        }
    }

    @Override
    public Loader<Cursor> onCreateLoader(int id, Bundle args) {
        return NoteStore.loader(this, "", folder, order, NoteStore.Scope.ALL,
                picking() || (hideLocked && folder != FolderStore.LOCKED));
    }

    @Override
    public void onLoadFinished(Loader<Cursor> loader, Cursor rows) {
        cards.swapCursor(rows);
        int size = cards.getCount();
        count.setText(getString(R.string.folder_notes_count, size));
        list.setVisibility(size == 0 ? View.GONE : View.VISIBLE);
        empty.setVisibility(size == 0 ? View.VISIBLE : View.GONE);
        emptyTitle.setText(folder == FolderStore.ALL ? R.string.empty_notes
                : folder == FolderStore.LOCKED ? R.string.empty_locked : R.string.empty_folder);
        emptyHint.setText(folder == FolderStore.LOCKED ? R.string.empty_locked_hint : R.string.empty_notes_hint);
        if (selection != null) selection.rowsChanged();
        updateNewNote(selection != null && selection.isActive());
        if (sidebar.isOpen()) {
            sidebar.refresh();
        }
    }

    @Override
    public void onLoaderReset(Loader<Cursor> loader) {
        cards.swapCursor(null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        long now = System.currentTimeMillis();
        new NoteTrash(this).prune(now);
        new DocumentStore(this).prune(now);
        findViewById(R.id.notes_host).setBackgroundColor(prefs.paperColor());
        NoteStore.Order nextOrder = prefs.noteOrder();
        boolean nextHideLocked = prefs.hideLocked();
        boolean changed = order != nextOrder || hideLocked != nextHideLocked;
        order = nextOrder;
        hideLocked = nextHideLocked;
        if (changed) reloadNotes();
        else cards.notifyDataSetChanged();
        if (workspace != null) workspace.foreground(true);
    }

    @Override
    protected void onPause() {
        if (workspace != null) workspace.foreground(false);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (workspace != null) workspace.destroy();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == AssistantVoice.MICROPHONE_PERMISSION && workspace != null) {
            workspace.permission(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED);
        }
    }

    @Override
    public void onBackPressed() {
        if (sidebar.isOpen()) {
            sidebar.close();
        } else if ((selection == null || !selection.close())
                && (workspace == null || !workspace.back()) && !cards.closeActions()) {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putLong(STATE_FOLDER, folder);
        if (workspace != null) {
            state.putString("workspace_tab_name", workspace.selectedTab());
            state.putBoolean("workspace_dictating", workspace.dictating());
        }
        state.putBoolean(STATE_DRAWER, sidebar.isOpen());
        if (selection != null) selection.save(state);
        super.onSaveInstanceState(state);
    }
}
