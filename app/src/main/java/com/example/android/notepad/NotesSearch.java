package com.example.android.notepad;

import android.app.Activity;
import android.app.LoaderManager;
import android.content.Intent;
import android.content.Loader;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import java.util.Collections;

public class NotesSearch extends Activity implements LoaderManager.LoaderCallbacks<Cursor> {
    static final String EXTRA_FOLDER = "search_folder";
    static final String EXTRA_ORDER = "search_order";
    private static final String STATE_KEYWORD = "keyword";
    private static final String STATE_FOLDER = "folder";
    private static final String STATE_SCOPE = "scope";
    private static final int SEARCH_LOADER = 1;
    private static final int SEARCH_DELAY_MS = 160;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable runSearch = this::refreshSearch;
    private EditText query;
    private View clear;
    private Button categoryButton;
    private NoteSwipeList results;
    private TextView count;
    private TextView empty;
    private RadioGroup scopes;
    private NoteCardsAdapter cards;
    private NoteSelection selection;
    private NoteStore.Order order;
    private long folder;
    private FolderStore folders;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.notes_search);
        findViewById(R.id.search_screen).setBackgroundColor(new WorkspacePrefs(this).paperColor());
        query = (EditText) findViewById(R.id.search_query);
        clear = findViewById(R.id.clear_search);
        categoryButton = (Button) findViewById(R.id.search_category);
        results = (NoteSwipeList) findViewById(android.R.id.list);
        count = (TextView) findViewById(R.id.search_count);
        empty = (TextView) findViewById(R.id.search_empty);
        scopes = (RadioGroup) findViewById(R.id.search_scope);

        folders = new FolderStore(this);
        folder = state == null ? getIntent().getLongExtra(EXTRA_FOLDER, FolderStore.ALL)
                : state.getLong(STATE_FOLDER, FolderStore.ALL);
        if (folder == FolderStore.LOCKED) {
            folder = FolderStore.ALL;
        }
        order = NoteStore.Order.fromName(getIntent().getStringExtra(EXTRA_ORDER));
        scopes.check(state == null ? R.id.search_all : state.getInt(STATE_SCOPE, R.id.search_all));
        if (state != null) {
            query.setText(state.getString(STATE_KEYWORD, ""));
            query.setSelection(query.length());
        }

        NoteStore store = new NoteStore(this);
        boolean picking = picking();
        cards = new NoteCardsAdapter(this, picking ? null : new NoteSwipeActions(this, store, folders,
                new NoteSwipeActions.Listener() {
                    @Override public void close() { cards.closeActions(); }
                    @Override public void showImportance(long noteId) { cards.reveal(noteId, true); }
                    @Override public void changeLock(NoteStore.Note note) { selection.requestLock(Collections.singletonList(note)); }
                }));
        results.setAdapter(cards);
        results.setOnItemClickListener((parent, view, position, id) -> {
            if (selection != null && selection.isActive()) selection.select(position);
            else if (!cards.closeActions()) openNote(NoteStore.uri(id));
        });
        if (!picking) {
            results.setOnNoteSwipe(cards::reveal);
            selection = new NoteSelection(this, store, folders, cards, (LinearLayout) findViewById(R.id.search_screen),
                    findViewById(R.id.search_header), active -> results.setOnNoteSwipe(active ? null : cards::reveal));
            selection.restore(state);
            results.setOnItemLongClickListener((parent, view, position, id) -> {
                hideKeyboard();
                selection.select(position);
                return true;
            });
        }
        findViewById(R.id.cancel_search).setOnClickListener(view -> finish());
        clear.setOnClickListener(view -> query.setText(""));
        categoryButton.setOnClickListener(view -> {
            folder = FolderStore.ALL;
            updateCategory();
            refreshSearch();
        });
        scopes.setOnCheckedChangeListener((group, checked) -> refreshSearch());
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                updateClear();
                handler.removeCallbacks(runSearch);
                if (keyword().isEmpty()) {
                    refreshSearch();
                } else {
                    handler.postDelayed(runSearch, SEARCH_DELAY_MS);
                }
            }
            @Override public void afterTextChanged(Editable text) {}
        });
        query.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) {
                return false;
            }
            hideKeyboard();
            refreshSearch();
            return true;
        });
        updateClear();
        updateCategory();
        refreshSearch();
    }

    private void updateClear() {
        clear.setVisibility(query.length() > 0 ? View.VISIBLE : View.GONE);
    }

    private void updateCategory() {
        categoryButton.setVisibility(folder == FolderStore.ALL ? View.GONE : View.VISIBLE);
        if (folder != FolderStore.ALL) {
            String name = folders.name(folder);
            categoryButton.setText(getString(R.string.search_category_label, name));
            categoryButton.setContentDescription(getString(R.string.clear_search_category, name));
        }
    }

    private String keyword() {
        return query.getText().toString().trim();
    }

    private void refreshSearch() {
        handler.removeCallbacks(runSearch);
        if (keyword().isEmpty()) {
            getLoaderManager().destroyLoader(SEARCH_LOADER);
            results.setVisibility(View.GONE);
            count.setVisibility(View.GONE);
            empty.setVisibility(View.GONE);
        } else {
            getLoaderManager().restartLoader(SEARCH_LOADER, null, this);
        }
    }

    private void hideKeyboard() {
        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(query.getWindowToken(), 0);
        }
        query.clearFocus();
    }

    private boolean picking() {
        String action = getIntent().getAction();
        return Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action);
    }

    private void openNote(Uri uri) {
        hideKeyboard();
        if (picking()) {
            NoteStore.Note note = new NoteStore(this).read(uri);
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
        int selected = scopes.getCheckedRadioButtonId();
        NoteStore.Scope scope = selected == R.id.search_title ? NoteStore.Scope.TITLE
                : selected == R.id.search_body ? NoteStore.Scope.BODY : NoteStore.Scope.ALL;
        return NoteStore.loader(this, keyword(), folder, order, scope, true);
    }

    @Override
    public void onLoadFinished(Loader<Cursor> loader, Cursor rows) {
        cards.swapCursor(rows);
        if (selection != null) selection.rowsChanged();
        int size = cards.getCount();
        count.setText(getString(R.string.result_count, size));
        count.setVisibility(View.VISIBLE);
        results.setVisibility(size > 0 ? View.VISIBLE : View.GONE);
        empty.setVisibility(size == 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onLoaderReset(Loader<Cursor> loader) {
        cards.swapCursor(null);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        if (selection != null) selection.save(state);
        state.putString(STATE_KEYWORD, query.getText().toString());
        state.putLong(STATE_FOLDER, folder);
        state.putInt(STATE_SCOPE, scopes.getCheckedRadioButtonId());
        super.onSaveInstanceState(state);
    }

    @Override
    public void onBackPressed() {
        if ((selection == null || !selection.close()) && !cards.closeActions()) super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int result, Intent data) {
        super.onActivityResult(requestCode, result, data);
        if (selection != null) selection.onActivityResult(requestCode, result, data);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(runSearch);
        super.onDestroy();
    }
}
