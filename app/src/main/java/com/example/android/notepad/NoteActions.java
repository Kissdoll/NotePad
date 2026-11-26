package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.SQLException;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class NoteActions {
    private static final String TAG = "NoteActions";
    private static final ExecutorService EXPORTS = Executors.newSingleThreadExecutor();

    interface ExportJob {
        int run(Context context, Uri destination) throws IOException;
    }

    private NoteActions() {}

    static void setPinned(Activity activity, NoteStore store, Uri uri, boolean pinned) {
        try {
            if (!store.setPinned(uri, pinned)) {
                FolderDialogs.feedback(activity, R.string.note_missing);
            }
        } catch (SQLException error) {
            Log.e(TAG, "Could not update note pin", error);
            FolderDialogs.feedback(activity, R.string.pin_failed);
        }
    }

    static void confirmDelete(Activity activity, NoteStore store, Uri note, Runnable afterDelete) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.delete_note)
                .setMessage(R.string.confirm_delete)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_note, (dialog, which) -> {
                    try {
                        boolean deleted = store.delete(note);
                        Toast.makeText(activity, deleted ? R.string.deleted_feedback : R.string.note_missing,
                                Toast.LENGTH_SHORT).show();
                        if (afterDelete != null) {
                            afterDelete.run();
                        }
                    } catch (SQLException error) {
                        Log.e(TAG, "Could not delete note", error);
                        Toast.makeText(activity, R.string.delete_failed, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    static void writeText(Context context, Intent destination, String text) {
        writeExport(context, destination, NoteExport.Format.TEXT.mime, (application, uri) -> {
            try (OutputStreamWriter writer = new OutputStreamWriter(openExport(application, uri),
                    Charset.forName("UTF-8"))) {
                writer.write(text);
            }
            return R.string.export_done;
        });
    }

    static OutputStream openExport(Context context, Uri destination) throws IOException {
        OutputStream stream = context.getContentResolver().openOutputStream(destination);
        if (stream == null) {
            throw new IOException("Document provider returned no output stream");
        }
        return stream;
    }

    static void writeExport(Context context, Intent result, String mime, ExportJob job) {
        Context application = context.getApplicationContext();
        Uri destination = result.getData();
        DocumentStore.keepReadAccess(application, destination, result.getFlags());
        EXPORTS.execute(() -> {
            int feedback;
            try {
                feedback = job.run(application, destination);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Could not write note export", error);
                feedback = R.string.export_failed;
            }
            if (feedback == R.string.export_done) {
                try {
                    new DocumentStore(application).remember(destination, mime);
                } catch (RuntimeException error) {
                    Log.w(TAG, "Could not record document", error);
                    feedback = R.string.export_saved_unindexed;
                }
            }
            final int message = feedback;
            new Handler(Looper.getMainLooper()).post(
                    () -> Toast.makeText(application, message, Toast.LENGTH_SHORT).show());
        });
    }
}
