package com.example.android.notepad;

import android.content.ContentUris;
import android.content.Context;
import android.net.Uri;

import static com.example.android.notepad.NotePad.Notes.TABLE_NAME;
import static com.example.android.notepad.NotePad.Notes._ID;

final class NoteFixture {
    private NoteFixture() {}

    static void remove(Context context, Uri uri) {
        FolderStore.database(context.getApplicationContext()).getWritableDatabase().delete(TABLE_NAME,
                _ID + "=?", new String[]{Long.toString(ContentUris.parseId(uri))});
    }
}
