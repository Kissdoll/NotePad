package com.example.android.notepad;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.AlignmentSpan;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Set;

final class NoteFormatting {
    static final String IMAGE = "[图片]";
    static final char UNCHECKED = '☐';
    static final char CHECKED = '☑';
    private static final Charset UTF8 = Charset.forName("UTF-8");

    enum Kind {
        BOLD, ITALIC, UNDERLINE, STRIKE, HIGHLIGHT, COLOR, SIZE, FONT, ALIGN, PHOTO;

        Object value(Object span) {
            switch (this) {
                case BOLD: return span instanceof StyleSpan && ((StyleSpan) span).getStyle() == Typeface.BOLD ? 1 : null;
                case ITALIC: return span instanceof StyleSpan && ((StyleSpan) span).getStyle() == Typeface.ITALIC ? 1 : null;
                case UNDERLINE: return span instanceof UnderlineSpan ? 1 : null;
                case STRIKE: return span instanceof StrikethroughSpan ? 1 : null;
                case HIGHLIGHT: return span instanceof BackgroundColorSpan ? ((BackgroundColorSpan) span).getBackgroundColor() : null;
                case COLOR: return span instanceof ForegroundColorSpan ? ((ForegroundColorSpan) span).getForegroundColor() : null;
                case SIZE: return span instanceof AbsoluteSizeSpan ? ((AbsoluteSizeSpan) span).getSize() : null;
                case FONT: return span instanceof TypefaceSpan ? ((TypefaceSpan) span).getFamily() : null;
                case ALIGN: return span instanceof AlignmentSpan.Standard ? ((AlignmentSpan) span).getAlignment().name() : null;
                case PHOTO: return span instanceof ImageSpan ? ((ImageSpan) span).getSource() : null;
                default: throw new AssertionError(this);
            }
        }

        Object span(Object value) {
            switch (this) {
                case BOLD: return new StyleSpan(Typeface.BOLD);
                case ITALIC: return new StyleSpan(Typeface.ITALIC);
                case UNDERLINE: return new UnderlineSpan();
                case STRIKE: return new StrikethroughSpan();
                case HIGHLIGHT: return new BackgroundColorSpan(((Number) value).intValue());
                case COLOR: return new ForegroundColorSpan(((Number) value).intValue());
                case SIZE: return new AbsoluteSizeSpan(((Number) value).intValue(), true);
                case FONT: return new TypefaceSpan((String) value);
                case ALIGN: return new AlignmentSpan.Standard(Layout.Alignment.valueOf((String) value));
                default: throw new AssertionError(this);
            }
        }
    }

    static String encode(Spanned text) {
        JSONArray runs = new JSONArray();
        for (Object span : text.getSpans(0, text.length(), Object.class)) {
            int start = text.getSpanStart(span);
            int end = text.getSpanEnd(span);
            if (start >= end || (text.getSpanFlags(span) & Spanned.SPAN_COMPOSING) != 0) continue;
            for (Kind kind : Kind.values()) {
                Object value = kind.value(span);
                if (value != null) {
                    if (kind != Kind.PHOTO || IMAGE.contentEquals(text.subSequence(start, end))) {
                        runs.put(new JSONArray().put(kind.name()).put(start).put(end).put(value));
                    }
                    break;
                }
            }
        }
        if (runs.length() == 0) return "";
        try {
            return new JSONObject().put("length", text.length()).put("hash", hash(text))
                    .put("runs", runs).toString();
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    static CharSequence decode(Context context, String text, String formatting) {
        if (formatting == null || formatting.isEmpty()) return text;
        SpannableStringBuilder result = new SpannableStringBuilder(text);
        try {
            JSONObject document = new JSONObject(formatting);
            int length = document.getInt("length");
            // Assistant appends keep the prefix intact. Rewritten plain text must not reuse old ranges.
            if (length < 0 || length > text.length() || !hash(text.substring(0, length)).equals(document.getString("hash"))
                    || (length < text.length() && text.charAt(length) != '\n')) {
                return text;
            }
            JSONArray runs = document.getJSONArray("runs");
            for (int i = 0; i < runs.length(); i++) {
                JSONArray run = runs.getJSONArray(i);
                Kind kind = Kind.valueOf(run.getString(0));
                int start = run.getInt(1);
                int end = run.getInt(2);
                if (start < 0 || start >= end || end > length) continue;
                if (kind == Kind.ALIGN && (lineStart(text, start) != start
                        || (end < text.length() && text.charAt(end - 1) != '\n'))) {
                    if (end == length && length < text.length()) end++;
                    else continue;
                }
                Object span = kind == Kind.PHOTO
                        ? IMAGE.equals(text.substring(start, end)) ? NoteImages.span(context, run.getString(3)) : null
                        : kind.span(run.get(3));
                if (span != null) result.setSpan(span, start, end, flags(kind, start, end));
            }
        } catch (JSONException | IllegalArgumentException | ClassCastException error) {
            Log.w("NoteFormatting", "Could not restore note formatting", error);
        }
        return result;
    }

    static void collectPhotos(String formatting, Set<String> names) {
        if (formatting == null || formatting.isEmpty()) return;
        try {
            JSONArray runs = new JSONObject(formatting).getJSONArray("runs");
            for (int i = 0; i < runs.length(); i++) {
                JSONArray run = runs.getJSONArray(i);
                if (Kind.PHOTO.name().equals(run.optString(0)) && NoteImages.validName(run.optString(3))) {
                    names.add(run.getString(3));
                }
            }
        } catch (JSONException error) {
            Log.w("NoteFormatting", "Could not read photo references", error);
        }
    }

    private static String hash(CharSequence text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(UTF8));
            return Base64.encodeToString(digest, Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException error) {
            throw new AssertionError(error);
        }
    }

    static Object valueAt(Spanned text, int start, int end, Kind kind) {
        for (Object span : text.getSpans(start, end, Object.class)) {
            Object value = kind.value(span);
            int left = text.getSpanStart(span);
            int right = text.getSpanEnd(span);
            if (kind == Kind.ALIGN && left < start && right == start) continue;
            if (value != null && left <= start && right >= end) return value;
        }
        return null;
    }

    static void apply(Editable text, int start, int end, Kind kind, Object value, boolean toggle) {
        Object current = valueAt(text, start, end, kind);
        if (toggle && value.equals(current)) value = null;
        for (Object span : text.getSpans(start, end, Object.class)) {
            Object oldValue = kind.value(span);
            if (oldValue == null) continue;
            int left = text.getSpanStart(span);
            int right = text.getSpanEnd(span);
            if ((left >= end && right > end) || (right <= start && left < start)) continue;
            text.removeSpan(span);
            if (left < start) text.setSpan(kind.span(oldValue), left, start, flags(kind, left, start));
            if (right > end) text.setSpan(kind.span(oldValue), end, right, flags(kind, end, right));
        }
        if (value != null) text.setSpan(kind.span(value), start, end, flags(kind, start, end));
    }

    private static int flags(Kind kind, int start, int end) {
        if (start == end) return Spannable.SPAN_INCLUSIVE_INCLUSIVE;
        return kind == Kind.ALIGN ? Spannable.SPAN_PARAGRAPH : Spannable.SPAN_EXCLUSIVE_EXCLUSIVE;
    }

    static int lineStart(CharSequence text, int position) {
        while (position > 0 && text.charAt(position - 1) != '\n') position--;
        return position;
    }

    static int lineEnd(CharSequence text, int position) {
        while (position < text.length() && text.charAt(position) != '\n') position++;
        return position;
    }

    static boolean hasCheckbox(CharSequence text, int start) {
        return start + 1 < text.length() && text.charAt(start + 1) == ' '
                && (text.charAt(start) == UNCHECKED || text.charAt(start) == CHECKED);
    }

    static int count(CharSequence text) {
        String plain = text.toString().replace(IMAGE, "").replace("☐ ", "").replace("☑ ", "");
        int count = 0;
        for (int offset = 0; offset < plain.length();) {
            int character = plain.codePointAt(offset);
            if (!Character.isWhitespace(character) && !Character.isSpaceChar(character)) count++;
            offset += Character.charCount(character);
        }
        return count;
    }
}
