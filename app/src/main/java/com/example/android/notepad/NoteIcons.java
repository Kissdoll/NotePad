package com.example.android.notepad;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.widget.ImageView;

final class NoteIcons {
    enum Icon {
        FOLDER, FOLDER_ADD, NOTES, UNFILED, LOCK, UNLOCK, PIN, TAG, DELETE, MORE, CHEVRON, TASK,
        MIC, STOP, SEND, PERSON, MOVE, EXPORT, DOCUMENT, BACK, UNDO, REDO, CHECK, WRITING, FORMAT,
        FONT, ALIGN_LEFT, ALIGN_CENTER, ALIGN_RIGHT, CHECKBOX, PHOTO, CLOSE, SEARCH, PENCIL,
        SPARKLE, SHRINK_TEXT, EXPAND_TEXT, SPELLCHECK
    }

    private NoteIcons() {}

    static void show(ImageView view, Icon icon, int color) {
        Context context = view.getContext();
        int size = FolderDialogs.dp(context, 24);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(size / 24f, size / 24f);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        switch (icon) {
            case CLOSE:
                line(canvas, paint, 6, 6, 18, 18);
                line(canvas, paint, 18, 6, 6, 18);
                break;
            case SEARCH:
                canvas.drawCircle(10, 10, 5.5f, paint);
                line(canvas, paint, 14, 14, 20, 20);
                break;
            case PENCIL:
                line(canvas, paint, 4, 20, 5.5f, 14.5f, 16.5f, 3.5f, 20.5f, 7.5f, 9.5f, 18.5f, 4, 20);
                line(canvas, paint, 14.5f, 5.5f, 18.5f, 9.5f);
                break;
            case SPARKLE:
                line(canvas, paint, 11, 3, 13.5f, 9.5f, 20, 12, 13.5f, 14.5f, 11, 21, 8.5f, 14.5f,
                        2, 12, 8.5f, 9.5f, 11, 3);
                line(canvas, paint, 19, 3, 19, 7);
                line(canvas, paint, 17, 5, 21, 5);
                break;
            case SHRINK_TEXT:
            case EXPAND_TEXT:
                if (icon == Icon.EXPAND_TEXT) canvas.scale(1, -1, 12, 12);
                line(canvas, paint, 4, 5, 20, 5);
                line(canvas, paint, 4, 19, 20, 19);
                line(canvas, paint, 12, 9, 12, 15);
                line(canvas, paint, 9, 12, 12, 15, 15, 12);
                break;
            case SPELLCHECK:
                line(canvas, paint, 3, 14, 7, 4, 11, 14);
                line(canvas, paint, 4.5f, 10.5f, 9.5f, 10.5f);
                line(canvas, paint, 12, 16, 15.5f, 19.5f, 21, 13);
                break;
            case BACK:
                line(canvas, paint, 14, 5, 7, 12, 14, 19);
                break;
            case UNDO:
            case REDO:
                if (icon == Icon.REDO) canvas.scale(-1, 1, 12, 12);
                line(canvas, paint, 9, 4, 4, 9, 9, 14);
                Path arrow = new Path();
                arrow.moveTo(4, 9);
                arrow.lineTo(14, 9);
                arrow.cubicTo(22, 9, 22, 20, 14, 20);
                arrow.lineTo(11, 20);
                canvas.drawPath(arrow, paint);
                break;
            case CHECK:
                line(canvas, paint, 4, 12, 9, 17, 20, 6);
                break;
            case WRITING:
                canvas.drawArc(new RectF(2, 4, 20, 22), -34, 299, false, paint);
                line(canvas, paint, 7, 16, 9.5f, 9, 12, 16);
                line(canvas, paint, 8, 14, 11, 14);
                line(canvas, paint, 15, 10, 15, 16);
                line(canvas, paint, 19, 2, 19, 7);
                line(canvas, paint, 16.5f, 4.5f, 21.5f, 4.5f);
                break;
            case FORMAT:
                canvas.drawRoundRect(new RectF(3, 3, 10, 21), 1, 1, paint);
                canvas.drawRoundRect(new RectF(14, 3, 21, 10), 1, 1, paint);
                canvas.drawRoundRect(new RectF(14, 14, 21, 21), 1, 1, paint);
                break;
            case FONT:
                line(canvas, paint, 2.5f, 18, 7.5f, 6, 12.5f, 18);
                line(canvas, paint, 4, 14, 11, 14);
                canvas.drawOval(new RectF(14, 11, 21, 18), paint);
                line(canvas, paint, 21, 11, 21, 18);
                break;
            case ALIGN_LEFT:
            case ALIGN_CENTER:
            case ALIGN_RIGHT:
                int offset = icon == Icon.ALIGN_LEFT ? 0 : icon == Icon.ALIGN_CENTER ? 2 : 4;
                line(canvas, paint, 3, 5, 21, 5);
                line(canvas, paint, 3 + offset, 10, 17 + offset, 10);
                line(canvas, paint, 3, 15, 21, 15);
                line(canvas, paint, 3 + offset, 20, 17 + offset, 20);
                break;
            case CHECKBOX:
                canvas.drawRoundRect(new RectF(3, 3, 21, 21), 2, 2, paint);
                line(canvas, paint, 7.5f, 12, 10.5f, 15, 17, 8.5f);
                break;
            case PHOTO:
                canvas.drawRoundRect(new RectF(2, 4, 22, 20), 2, 2, paint);
                canvas.drawCircle(16.5f, 9, 1.5f, paint);
                line(canvas, paint, 3, 17, 8, 12, 13, 17, 16, 14, 21, 18);
                break;
            case FOLDER:
            case FOLDER_ADD:
                line(canvas, paint, 3, 8, 3, 5, 9, 5, 12, 8, 21, 8, 21, 19, 3, 19, 3, 8, 21, 8);
                if (icon == Icon.FOLDER_ADD) {
                    canvas.drawLine(9, 13.5f, 15, 13.5f, paint);
                    canvas.drawLine(12, 10.5f, 12, 16.5f, paint);
                }
                break;
            case NOTES:
            case UNFILED:
                canvas.drawRoundRect(new RectF(5, 3, 19, 21), 2, 2, paint);
                if (icon == Icon.NOTES) {
                    canvas.drawLine(9, 9, 15, 9, paint);
                    canvas.drawLine(9, 14, 15, 14, paint);
                } else {
                    canvas.drawLine(9, 12, 15, 12, paint);
                }
                break;
            case LOCK:
            case UNLOCK:
                canvas.drawRoundRect(new RectF(5, 11, 19, 21), 2, 2, paint);
                canvas.drawArc(new RectF(8, 4, 16, 12), 180, 180, false, paint);
                canvas.drawLine(8, 8, 8, icon == Icon.LOCK ? 11 : 9, paint);
                canvas.drawLine(16, 8, 16, 11, paint);
                break;
            case PIN:
                line(canvas, paint, 7, 3, 17, 3, 15, 6, 15, 10, 19, 14, 5, 14, 9, 10, 9, 6, 7, 3);
                canvas.drawLine(12, 14, 12, 21, paint);
                break;
            case TAG:
                line(canvas, paint, 3, 4, 11, 4, 21, 14, 14, 21, 3, 10, 3, 4);
                canvas.drawCircle(7.5f, 8, 0.8f, paint);
                break;
            case DELETE:
                line(canvas, paint, 6, 8, 7, 21, 17, 21, 18, 8);
                canvas.drawLine(4, 7, 20, 7, paint);
                canvas.drawLine(9, 4, 15, 4, paint);
                canvas.drawLine(10, 11, 10, 17, paint);
                canvas.drawLine(14, 11, 14, 17, paint);
                break;
            case MORE:
                paint.setStyle(Paint.Style.FILL);
                for (int x = 5; x <= 19; x += 7) {
                    canvas.drawCircle(x, 12, 1.6f, paint);
                }
                break;
            case TASK:
                canvas.drawCircle(12, 12, 8.5f, paint);
                line(canvas, paint, 8, 12, 11, 15, 16, 9);
                break;
            case MIC:
                canvas.drawRoundRect(new RectF(9, 3, 15, 15), 3, 3, paint);
                canvas.drawArc(new RectF(6, 5, 18, 18), 0, 180, false, paint);
                canvas.drawLine(12, 18, 12, 21, paint);
                canvas.drawLine(9, 21, 15, 21, paint);
                break;
            case STOP:
                paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(new RectF(6, 6, 18, 18), 2, 2, paint);
                break;
            case SEND:
                line(canvas, paint, 3, 4, 21, 12, 3, 20, 6, 12, 3, 4);
                canvas.drawLine(6, 12, 21, 12, paint);
                break;
            case PERSON:
                canvas.drawCircle(12, 7, 3.5f, paint);
                canvas.drawArc(new RectF(4, 13, 20, 25), 183, 174, false, paint);
                break;
            case DOCUMENT:
                line(canvas, paint, 6, 3, 14, 3, 19, 8, 19, 21, 6, 21, 6, 3);
                line(canvas, paint, 14, 3, 14, 8, 19, 8);
                canvas.drawLine(9, 13, 16, 13, paint);
                canvas.drawLine(9, 16.5f, 16, 16.5f, paint);
                break;
            case EXPORT:
                line(canvas, paint, 17, 5, 4, 5, 4, 19, 17, 19, 17, 16);
                line(canvas, paint, 10, 12, 21, 12, 17, 8);
                line(canvas, paint, 21, 12, 17, 16);
                break;
            case MOVE:
                line(canvas, paint, 3, 9, 13, 9, 13, 5, 21, 12, 13, 19, 13, 15, 3, 15, 3, 9);
                break;
            case CHEVRON:
                line(canvas, paint, 9, 6, 15, 12, 9, 18);
                break;
        }
        view.setImageBitmap(bitmap);
    }

    private static void line(Canvas canvas, Paint paint, float... points) {
        Path path = new Path();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        canvas.drawPath(path, paint);
    }
}
