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
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.database.Cursor;
import android.database.SQLException;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayList;

import static com.example.android.notepad.NoteIcons.Icon;

public class NoteEditor extends Activity {
    static final String EXTRA_FOLDER = "com.example.android.notepad.folder";
    private static final String STATE_FOLDER = "folder";
    private static final String STATE_VERIFYING = "verifying";
    private static final String TAG = "NoteEditor";
    private static final int EXPORT_TEXT = 1;
    private static final int SHARE = 2;
    private static final int COPY = 3;
    private static final int DELETE = 4;
    private static final int VERIFY_NOTE = 5;
    private static final int PICK_PHOTO = 6;
    private static final int TAKE_PHOTO = 7;
    private static final int CAMERA_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final int GENERATED_TITLE_LENGTH = 48;

    private NoteStore store;
    private Uri uri;
    private NoteStore.Note previous;
    private EditText title;
    private EditText body;
    private Button category;
    private FolderStore folders;
    private long folder;
    private boolean verifying;
    private boolean authenticated;
    private CheckBox pinned;
    private boolean pasteOnFocus;
    private String originalFormatting = "";
    private long displayedDate;
    private Bundle deferredState;
    private NoteBodyEditor bodyEditor;
    private NoteEditorTools tools;
    private Uri capture;
    private int photoStart;
    private int photoEnd;
    private boolean saved;
    private boolean importing;
    private final ArrayList<String> draftImages = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new NoteStore(this);
        folders = new FolderStore(this);
        deferredState = state;
        displayedDate = state == null ? System.currentTimeMillis() : state.getLong("displayedDate");
        if (state != null) {
            capture = state.getParcelable("capture");
            photoStart = state.getInt("photoStart");
            photoEnd = state.getInt("photoEnd");
            ArrayList<String> restored = state.getStringArrayList("draftImages");
            if (restored != null) draftImages.addAll(restored);
        }

        Intent intent = getIntent();
        String action = intent.getAction();
        boolean creating = Intent.ACTION_INSERT.equals(action) || Intent.ACTION_PASTE.equals(action);
        if (!creating) {
            uri = intent.getData();
            if (!NoteStore.isNoteUri(uri) || (previous = store.read(uri)) == null) {
                toast(R.string.note_missing);
                finish();
                return;
            }
        }

        long initialFolder = previous == null ? intent.getLongExtra(EXTRA_FOLDER, FolderStore.ROOT) : previous.folder;
        folder = state == null ? initialFolder : state.getLong(STATE_FOLDER, initialFolder);
        if (folder != FolderStore.ROOT && folders.tree().find(folder) == null) {
            folder = FolderStore.ROOT;
        }
        if (previous != null && previous.locked) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            authenticated = Boolean.TRUE.equals(getLastNonConfigurationInstance());
            if (!authenticated) {
                if (state != null && state.getBoolean(STATE_VERIFYING)) {
                    verifying = true;
                } else {
                    verifying = NoteLock.request(this, VERIFY_NOTE, this::finish);
                }
                return;
            }
        }
        showEditor(state == null && Intent.ACTION_PASTE.equals(action));
    }

    private void showEditor(boolean paste) {
        setContentView(R.layout.note_editor);
        title = (EditText) findViewById(R.id.editor_title);
        body = (EditText) findViewById(R.id.note);
        WorkspacePrefs prefs = new WorkspacePrefs(this);
        findViewById(R.id.editor_screen).setBackgroundColor(prefs.paperColor());
        body.setTextSize(prefs.fontSize());
        category = (Button) findViewById(R.id.editor_category);
        updateFolder();
        category.setOnClickListener(view -> FolderDialogs.choose(this, folders, R.string.category_label, folder, 0,
                chosen -> {
                    folder = chosen;
                    updateFolder();
                }));
        pinned = (CheckBox) findViewById(R.id.editor_pinned);
        TextView detail = (TextView) findViewById(R.id.editor_updated);
        if (previous != null) {
            originalFormatting = store.readFormatting(uri);
            title.setText(previous.title);
            body.setText(NoteFormatting.decode(this, previous.body, originalFormatting));
            pinned.setChecked(previous.pinned);
            if (previous.lastUpdated() > 0) displayedDate = previous.lastUpdated();
        }
        detail.setText(DateFormat.format("yyyy/MM/dd HH:mm", displayedDate));
        if (deferredState != null && deferredState.containsKey("draftBody")) {
            title.setText(deferredState.getString("draftTitle"));
            body.setText(NoteFormatting.decode(this, deferredState.getString("draftBody"),
                    deferredState.getString("draftFormatting")));
            pinned.setChecked(deferredState.getBoolean("draftPinned"));
            body.setSelection(Math.min(body.length(), deferredState.getInt("selectionStart")),
                    Math.min(body.length(), deferredState.getInt("selectionEnd")));
        }
        deferredState = null;
        pasteOnFocus = paste;
        if (prefs.showWords()) {
            TextView words = (TextView) findViewById(R.id.editor_words);
            words.setVisibility(View.VISIBLE);
            refreshWords(words, body.getText());
            body.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                    refreshWords(words, text);
                }
                @Override public void afterTextChanged(Editable text) {}
            });
        }
        LinearLayout header = (LinearLayout) findViewById(R.id.editor_header);
        headerButton(header, Icon.BACK, getString(R.string.back)).setOnClickListener(view -> onBackPressed());
        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        ImageButton undo = headerButton(header, Icon.UNDO, "撤销");
        ImageButton redo = headerButton(header, Icon.REDO, "重做");
        headerButton(header, Icon.MORE, getString(R.string.more_actions)).setOnClickListener(this::showActions);
        headerButton(header, Icon.CHECK, getString(R.string.save_note)).setOnClickListener(view -> saveAndClose(false));
        bodyEditor = new NoteBodyEditor(title, body, undo, redo);
        tools = new NoteEditorTools(this, bodyEditor, previous != null && previous.locked, this::chooseImage);
    }

    private ImageButton headerButton(LinearLayout header, Icon icon, String label) {
        ImageButton button = NoteEditorTools.iconButton(this, icon, label, getResources().getColor(R.color.ink));
        int size = FolderDialogs.dp(this, 48);
        header.addView(button, new LinearLayout.LayoutParams(size, size));
        return button;
    }

    private void updateFolder() {
        category.setText("|  " + getString(R.string.filter_label, folders.name(folder)));
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putLong(STATE_FOLDER, folder);
        state.putBoolean(STATE_VERIFYING, verifying);
        state.putLong("displayedDate", displayedDate);
        state.putParcelable("capture", capture);
        state.putInt("photoStart", photoStart);
        state.putInt("photoEnd", photoEnd);
        state.putStringArrayList("draftImages", draftImages);
        if (body != null) {
            state.putString("draftTitle", title.getText().toString());
            state.putString("draftBody", body.getText().toString());
            state.putString("draftFormatting", NoteFormatting.encode(body.getText()));
            state.putBoolean("draftPinned", pinned.isChecked());
            state.putInt("selectionStart", bodyEditor.start());
            state.putInt("selectionEnd", bodyEditor.end());
        }
        super.onSaveInstanceState(state);
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return authenticated ? Boolean.TRUE : null;
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && pasteOnFocus) {
            pasteOnFocus = false;
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                ClipData.Item item = clip.getItemAt(0);
                if (!pasteLinkedNote(item.getUri())) {
                    body.setText(item.coerceToText(this));
                }
            }
        }
    }

    private boolean pasteLinkedNote(Uri source) {
        if (source == null) {
            return false;
        }
        try {
            if (!NotePad.Notes.CONTENT_ITEM_TYPE.equals(getContentResolver().getType(source))) {
                return false;
            }
            try (Cursor cursor = getContentResolver().query(source,
                    new String[]{NotePad.Notes.COLUMN_NAME_TITLE, NotePad.Notes.COLUMN_NAME_NOTE},
                    NoteStore.isNoteUri(source) ? NotePad.Notes.COLUMN_NAME_LOCKED + "=0" : null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    title.setText(cursor.getString(0));
                    body.setText(cursor.getString(1));
                    return true;
                }
            }
        } catch (SecurityException | IllegalArgumentException error) {
            Log.w(TAG, "The linked clipboard note could not be read", error);
        }
        return false;
    }

    @Override
    public void onBackPressed() {
        if (body == null) {
            super.onBackPressed();
        } else if (!tools.close()) {
            saveAndClose(true);
        }
    }

    private void saveAndClose(boolean fromBack) {
        String headline = title.getText().toString().trim();
        String content = body.getText().toString();
        if (headline.isEmpty() && content.trim().isEmpty()) {
            if (!fromBack) {
                toast(R.string.note_needs_content);
            } else if (previous == null || (previous.title.trim().isEmpty() && previous.body.trim().isEmpty())) {
                finish();
            } else {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.discard_changes)
                        .setMessage(R.string.empty_edit_hint)
                        .setNegativeButton(R.string.continue_editing, null)
                        .setPositiveButton(R.string.discard_changes, (dialog, which) -> finish())
                        .show();
            }
            return;
        }
        try {
            String formatting = NoteFormatting.encode(body.getText());
            Uri savedUri = store.save(uri, previous, headline.isEmpty() ? generatedTitle(content) : headline,
                    content, folder, pinned.isChecked(), originalFormatting, formatting);
            if (savedUri == null) {
                toast(R.string.note_missing);
                return;
            }
            saved = true;
            Intent result = new Intent(savedUri.toString(), savedUri);
            if (previous == null || !previous.locked) {
                result.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            setResult(RESULT_OK, result);
            finish();
        } catch (IllegalArgumentException error) {
            folder = FolderStore.ROOT;
            updateFolder();
            toast(R.string.folder_missing);
        } catch (SQLException error) {
            Log.e(TAG, "Could not save note", error);
            toast(R.string.save_failed);
        }
    }

    private static String generatedTitle(String content) {
        String text = content.trim();
        int lineEnd = text.indexOf('\n');
        String line = (lineEnd == -1 ? text : text.substring(0, lineEnd)).trim();
        int length = Math.min(GENERATED_TITLE_LENGTH, line.codePointCount(0, line.length()));
        return line.substring(0, line.offsetByCodePoints(0, length));
    }

    private void showActions(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, SHARE, 0, R.string.share_note);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            menu.getMenu().add(0, EXPORT_TEXT, 1, R.string.export_note);
        }
        menu.getMenu().add(0, COPY, 2, R.string.copy_content);
        if (uri != null) {
            menu.getMenu().add(0, DELETE, 3, R.string.delete_note);
        }
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case DELETE:
                    NoteActions.confirmDelete(this, store, uri, this::finish);
                    break;
                case COPY:
                    copyBody();
                    break;
                case EXPORT_TEXT:
                    exportNote();
                    break;
                case SHARE:
                    shareNote();
                    break;
                default:
                    return false;
            }
            return true;
        });
        menu.show();
    }

    private void copyBody() {
        String content = body.getText().toString();
        if (content.trim().isEmpty()) {
            toast(R.string.no_body);
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.copy_content), content));
            toast(R.string.copied_feedback);
        }
    }

    private String documentTitle() {
        String text = title.getText().toString().trim();
        if (text.isEmpty()) {
            text = generatedTitle(body.getText().toString());
        }
        return text.isEmpty() ? getString(R.string.untitled) : text;
    }

    private String documentText() {
        String content = body.getText().toString();
        return content.trim().isEmpty() ? documentTitle() : documentTitle() + "\n\n" + content;
    }

    private boolean hasContent() {
        if (title.getText().toString().trim().isEmpty() && body.getText().toString().trim().isEmpty()) {
            toast(R.string.note_needs_content);
            return false;
        }
        return true;
    }

    private void shareNote() {
        if (hasContent()) {
            Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, documentTitle())
                    .putExtra(Intent.EXTRA_TEXT, documentText());
            try {
                startActivity(Intent.createChooser(share, getString(R.string.share_note)));
            } catch (ActivityNotFoundException error) {
                toast(R.string.no_share_app);
            }
        }
    }

    private void refreshWords(TextView words, CharSequence text) {
        words.setText(getString(R.string.editor_word_count, NoteFormatting.count(text)));
    }

    private void exportNote() {
        if (!hasContent()) {
            return;
        }
        NoteExport.chooseDestination(this, EXPORT_TEXT, NoteExport.Format.TEXT, documentTitle());
    }

    private void chooseImage() {
        if (importing) return;
        new AlertDialog.Builder(this).setTitle("插入图片")
                .setItems(new String[]{"从相册选择", "拍照"}, (dialog, index) -> {
                    photoStart = bodyEditor.start();
                    photoEnd = bodyEditor.end();
                    if (index == 0) launchGallery();
                    else launchCamera();
                }).setNegativeButton("取消", null).show();
    }

    private void launchGallery() {
        Intent gallery = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            startActivityForResult(gallery, PICK_PHOTO);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "没有可用的相册应用", Toast.LENGTH_SHORT).show();
        }
    }

    private void launchCamera() {
        capture = NoteImageProvider.captureUri(this);
        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                .putExtra(MediaStore.EXTRA_OUTPUT, capture).addFlags(CAMERA_FLAGS);
        if (Build.VERSION.SDK_INT >= 16) camera.setClipData(ClipData.newRawUri("photo", capture));
        try {
            startActivityForResult(camera, TAKE_PHOTO);
        } catch (ActivityNotFoundException | SecurityException error) {
            discardCapture(capture);
            capture = null;
            Toast.makeText(this, "无法打开相机", Toast.LENGTH_SHORT).show();
        }
    }

    private void importPhoto(Uri source, boolean camera) {
        importing = true;
        int start = photoStart;
        int end = photoEnd;
        AlertDialog progress = new AlertDialog.Builder(this).setMessage("正在导入图片…")
                .setCancelable(false).show();
        new Thread(() -> {
            String result = null;
            try {
                result = NoteImages.importPhoto(this, source);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Note image could not be imported", error);
            } finally {
                if (camera) discardCapture(source);
            }
            String name = result;
            runOnUiThread(() -> {
                importing = false;
                if (isFinishing() || (Build.VERSION.SDK_INT >= 17 && isDestroyed())) {
                    if (name != null) NoteImages.file(this, name).delete();
                    return;
                }
                progress.dismiss();
                if (name != null && bodyEditor.addPhoto(name, start, end)) {
                    draftImages.add(name);
                } else {
                    if (name != null) NoteImages.file(this, name).delete();
                    Toast.makeText(this, "无法导入这张图片，请重试", Toast.LENGTH_SHORT).show();
                }
            });
        }, "note-image-import").start();
    }

    private void discardCapture(Uri source) {
        revokeUriPermission(source, CAMERA_FLAGS);
        NoteImageProvider.captureFile(this, source).delete();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (requestCode == VERIFY_NOTE) {
            verifying = false;
            if (resultCode != RESULT_OK || (previous = store.read(uri)) == null) {
                finish();
                return;
            }
            authenticated = true;
            showEditor(false);
            return;
        }
        if (requestCode == PICK_PHOTO && body != null && resultCode == RESULT_OK
                && result != null && result.getData() != null) {
            importPhoto(result.getData(), false);
            return;
        }
        if (requestCode == TAKE_PHOTO && capture != null) {
            Uri source = capture;
            capture = null;
            if (body != null && resultCode == RESULT_OK) importPhoto(source, true);
            else discardCapture(source);
            return;
        }
        if (requestCode == EXPORT_TEXT && body != null && resultCode == RESULT_OK
                && result != null && result.getData() != null) {
            NoteActions.writeText(this, result, documentText());
        }
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            if (capture != null) discardCapture(capture);
            String used = saved && body != null ? NoteFormatting.encode(body.getText()) : "";
            for (String name : draftImages) {
                if (!used.contains("\"" + name + "\"")) NoteImages.file(this, name).delete();
            }
        }
        super.onDestroy();
    }

    private void toast(int message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
