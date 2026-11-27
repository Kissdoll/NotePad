package com.example.android.notepad;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.text.style.ImageSpan;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import java.util.regex.Pattern;

final class NoteImages {
    private static final int MAX_SOURCE_BYTES = 48 * 1024 * 1024;
    private static final int MAX_EDGE = 1200;
    private static final Pattern NAME = Pattern.compile("[a-f0-9-]{36}\\.(jpg|png)");

    static boolean validName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    static File file(Context context, String name) {
        return new File(new File(context.getFilesDir(), "note-images"), name);
    }

    static String importPhoto(Context context, Uri source) throws IOException {
        File staged = File.createTempFile("note-import-", ".image", context.getCacheDir());
        try {
            try (InputStream input = context.getContentResolver().openInputStream(source);
                    FileOutputStream output = new FileOutputStream(staged)) {
                if (input == null) throw new IOException("Cannot open image");
                byte[] buffer = new byte[8192];
                int total = 0;
                int length;
                while ((length = input.read(buffer)) != -1) {
                    total += length;
                    if (total > MAX_SOURCE_BYTES) throw new IOException("Image source too large");
                    output.write(buffer, 0, length);
                }
            }
            return saveBitmap(context, staged);
        } finally {
            staged.delete();
        }
    }

    private static String saveBitmap(Context context, File staged) throws IOException {
        String path = staged.getAbsolutePath();
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Unsupported image");
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        int edge = Math.max(options.outWidth, options.outHeight);
        while (edge / options.inSampleSize > MAX_EDGE * 2) options.inSampleSize *= 2;
        Bitmap bitmap = BitmapFactory.decodeFile(path, options);
        if (bitmap == null) throw new IOException("Could not decode image");
        Matrix transform = orientation(path);
        float scale = Math.min(1f, (float) MAX_EDGE / Math.max(bitmap.getWidth(), bitmap.getHeight()));
        transform.postScale(scale, scale);
        Bitmap normalized = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), transform, true);
        if (normalized != bitmap) bitmap.recycle();
        boolean png = "image/png".equals(options.outMimeType);
        String name = UUID.randomUUID().toString() + (png ? ".png" : ".jpg");
        File destination = file(context, name);
        boolean saved = false;
        try {
            File parent = destination.getParentFile();
            if (!parent.mkdirs() && !parent.isDirectory()) throw new IOException("Cannot create image storage");
            try (FileOutputStream output = new FileOutputStream(destination)) {
                if (!normalized.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 90, output)) {
                    throw new IOException("Could not write image");
                }
            }
            saved = true;
            return name;
        } finally {
            normalized.recycle();
            if (!saved) destination.delete();
        }
    }

    private static Matrix orientation(String path) {
        Matrix matrix = new Matrix();
        try {
            switch (new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: matrix.setScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_180: matrix.setRotate(180); break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL: matrix.setScale(1, -1); break;
                case ExifInterface.ORIENTATION_TRANSPOSE: matrix.setRotate(90); matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_90: matrix.setRotate(90); break;
                case ExifInterface.ORIENTATION_TRANSVERSE: matrix.setRotate(-90); matrix.postScale(-1, 1); break;
                case ExifInterface.ORIENTATION_ROTATE_270: matrix.setRotate(-90); break;
                default: break;
            }
        } catch (IOException ignored) {
            // Bitmap formats without EXIF already use the decoded orientation.
        }
        return matrix;
    }

    static ImageSpan span(Context context, String name) {
        if (!validName(name)) return null;
        int dp = Math.min(320, Math.max(60, (int) (context.getResources().getDisplayMetrics().widthPixels
                / context.getResources().getDisplayMetrics().density) - 56));
        int maxWidth = FolderDialogs.dp(context, dp);
        String path = file(context, name).getAbsolutePath();
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        int maxHeight = FolderDialogs.dp(context, 320);
        int edge = Math.max(options.outWidth, options.outHeight);
        int maxEdge = Math.max(maxWidth, maxHeight);
        while (edge / options.inSampleSize > maxEdge * 2) options.inSampleSize *= 2;
        Bitmap bitmap = BitmapFactory.decodeFile(path, options);
        if (bitmap == null) return null;
        float scale = Math.min(1f, Math.min((float) maxWidth / bitmap.getWidth(), (float) maxHeight / bitmap.getHeight()));
        BitmapDrawable drawable = new BitmapDrawable(context.getResources(), bitmap);
        drawable.setBounds(0, 0, Math.max(1, Math.round(bitmap.getWidth() * scale)),
                Math.max(1, Math.round(bitmap.getHeight() * scale)));
        return new ImageSpan(drawable, name);
    }
}
