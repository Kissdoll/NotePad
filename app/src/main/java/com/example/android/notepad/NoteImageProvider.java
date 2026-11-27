package com.example.android.notepad;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.UUID;

public final class NoteImageProvider extends ContentProvider {
    static Uri captureUri(Context context) {
        return new Uri.Builder().scheme("content").authority(context.getPackageName() + ".camera")
                .appendPath(UUID.randomUUID().toString() + ".jpg").build();
    }

    static File captureFile(Context context, Uri uri) {
        String name = uri.getLastPathSegment();
        if (uri.getPathSegments().size() != 1 || !NoteImages.validName(name)) {
            throw new IllegalArgumentException("Invalid photo name");
        }
        return new File(context.getCacheDir(), name);
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) { return "image/jpeg"; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        int flags;
        switch (mode) {
            case "r":
                flags = ParcelFileDescriptor.MODE_READ_ONLY;
                break;
            case "w":
            case "wt":
                flags = ParcelFileDescriptor.MODE_WRITE_ONLY | ParcelFileDescriptor.MODE_CREATE
                        | ParcelFileDescriptor.MODE_TRUNCATE;
                break;
            case "rw":
                flags = ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE;
                break;
            case "rwt":
                flags = ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE
                        | ParcelFileDescriptor.MODE_TRUNCATE;
                break;
            default:
                throw new FileNotFoundException("Unsupported photo access mode");
        }
        return ParcelFileDescriptor.open(captureFile(getContext(), uri), flags);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        File file = captureFile(getContext(), uri);
        if (projection == null) projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        Object[] row = new Object[projection.length];
        for (int i = 0; i < projection.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(projection[i])) row[i] = file.getName();
            if (OpenableColumns.SIZE.equals(projection[i])) row[i] = file.length();
        }
        MatrixCursor cursor = new MatrixCursor(projection, 1);
        cursor.addRow(row);
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
