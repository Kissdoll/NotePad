package com.example.android.notepad;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;

import org.xmlpull.v1.XmlSerializer;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class NoteExport {
    enum Format {
        WORD(R.string.export_word, ".docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        TEXT(R.string.export_plain, ".txt", "text/plain"),
        MARKDOWN(R.string.export_markdown, ".md", "text/markdown");

        final int label;
        final String extension;
        final String mime;

        Format(int label, String extension, String mime) {
            this.label = label;
            this.extension = extension;
            this.mime = mime;
        }
    }

    interface Choice {
        void select(Format format);
    }

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String XML_NS = "http://www.w3.org/XML/1998/namespace";
    private static final String TYPES = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Override PartName=\"/word/document.xml\""
            + " ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
            + "</Types>";
    private static final String ROOT_RELS = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Target=\"word/document.xml\""
            + " Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\"/>"
            + "</Relationships>";

    private NoteExport() {}

    static void showFormats(Activity activity, Choice choice) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        WorkspaceViews views = new WorkspaceViews(activity);
        LinearLayout frame = views.column();
        frame.setPadding(views.dp(16), 0, views.dp(16), views.dp(12));
        LinearLayout sheet = views.column();
        sheet.setBackgroundResource(R.drawable.note_sheet_surface);
        sheet.setPadding(views.dp(16), views.dp(12), views.dp(16), views.dp(9));
        frame.addView(sheet, new LinearLayout.LayoutParams(-1, -2));
        for (Format format : Format.values()) {
            Button option = views.button(format.label, clicked -> {
                dialog.dismiss();
                choice.select(format);
            });
            option.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
            option.setTextSize(17);
            option.setTextColor(views.color(R.color.ink));
            option.setBackgroundResource(android.R.color.transparent);
            sheet.addView(option, new LinearLayout.LayoutParams(-1, views.dp(56)));
            if (format != Format.MARKDOWN) {
                View line = new View(activity);
                line.setBackgroundColor(views.color(R.color.border));
                sheet.addView(line, new LinearLayout.LayoutParams(-1, views.dp(1)));
            }
        }
        Button cancel = views.button(R.string.cancel, button -> dialog.dismiss());
        cancel.setBackgroundResource(android.R.color.transparent);
        views.append(sheet, cancel, 6);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setContentView(frame);
        Window window = dialog.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setGravity(Gravity.BOTTOM);
        dialog.show();
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static boolean chooseDestination(Activity activity, int request, Format format, String title) {
        if (Build.VERSION.SDK_INT < 19) {
            FolderDialogs.feedback(activity, R.string.no_file_picker);
            return false;
        }
        String name = safeFilename(title) + format.extension;
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(format.mime).putExtra(Intent.EXTRA_TITLE, name);
        try {
            activity.startActivityForResult(create, request);
            return true;
        } catch (ActivityNotFoundException error) {
            FolderDialogs.feedback(activity, R.string.no_file_picker);
            return false;
        }
    }

    static void export(Context context, Intent destination, Format format, long[] references) {
        NoteActions.writeExport(context, destination, format.mime, (application, uri) -> {
            List<NoteStore.Note> notes = new NoteStore(application).readSelected(references);
            if (notes.size() != references.length / 2) return R.string.selection_changed;
            for (NoteStore.Note note : notes) {
                if (note.locked) return R.string.export_unlock_first;
            }
            write(NoteActions.openExport(application, uri), format, notes, application.getString(R.string.untitled));
            return R.string.export_done;
        });
    }

    static void write(OutputStream destination, Format format, List<NoteStore.Note> notes, String untitled)
            throws IOException {
        if (format == Format.WORD) {
            word(destination, notes, untitled);
            return;
        }
        boolean markdown = format == Format.MARKDOWN;
        try (Writer writer = new OutputStreamWriter(destination, UTF8)) {
            for (int index = 0; index < notes.size(); index++) {
                if (index > 0) writer.write(markdown ? "\n\n---\n\n" : "\n\n\n");
                NoteStore.Note note = notes.get(index);
                String title = heading(note, untitled);
                if (markdown) writer.write("# ");
                writer.write(markdown ? markdownTitle(title) : title);
                if (!note.body.isEmpty()) {
                    writer.write("\n\n");
                    writer.write(note.body);
                }
            }
            writer.write('\n');
        }
    }

    private static String safeFilename(String title) {
        String name = title.trim().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        int length = Math.min(60, name.codePointCount(0, name.length()));
        name = name.substring(0, name.offsetByCodePoints(0, length)).replaceAll("[. ]+$", "");
        return name.isEmpty() ? "NotePad" : name;
    }

    private static String heading(NoteStore.Note note, String untitled) {
        String title = note.title.replace('\r', ' ').replace('\n', ' ').trim();
        return title.isEmpty() ? untitled : title;
    }

    private static String markdownTitle(String title) {
        StringBuilder escaped = new StringBuilder();
        for (int index = 0; index < title.length(); index++) {
            char c = title.charAt(index);
            if ("\\#*_[]()<>!&".indexOf(c) >= 0 || c == '\u0060') escaped.append('\\');
            escaped.append(c);
        }
        return escaped.toString();
    }

    private static void word(OutputStream destination, List<NoteStore.Note> notes, String untitled) throws IOException {
        try (ZipOutputStream archive = new ZipOutputStream(destination)) {
            entry(archive, "[Content_Types].xml", TYPES);
            entry(archive, "_rels/.rels", ROOT_RELS);
            archive.putNextEntry(new ZipEntry("word/document.xml"));
            XmlSerializer xml = Xml.newSerializer();
            xml.setOutput(archive, "UTF-8");
            xml.startDocument("UTF-8", true);
            xml.setPrefix("w", WORD_NS);
            xml.startTag(WORD_NS, "document").startTag(WORD_NS, "body");
            for (int index = 0; index < notes.size(); index++) {
                NoteStore.Note note = notes.get(index);
                paragraph(xml, heading(note, untitled), true, index > 0);
                if (!note.body.isEmpty()) {
                    for (String line : note.body.split("\\r\\n|\\n|\\r", -1)) {
                        paragraph(xml, line, false, false);
                    }
                }
            }
            xml.endTag(WORD_NS, "body").endTag(WORD_NS, "document");
            xml.endDocument();
            archive.closeEntry();
        }
    }

    private static void entry(ZipOutputStream archive, String path, String content) throws IOException {
        archive.putNextEntry(new ZipEntry(path));
        archive.write(content.getBytes(UTF8));
        archive.closeEntry();
    }

    private static void paragraph(XmlSerializer xml, String value, boolean title, boolean newPage) throws IOException {
        xml.startTag(WORD_NS, "p");
        if (title) {
            xml.startTag(WORD_NS, "pPr");
            xml.startTag(WORD_NS, "keepNext").endTag(WORD_NS, "keepNext");
            if (newPage) xml.startTag(WORD_NS, "pageBreakBefore").endTag(WORD_NS, "pageBreakBefore");
            xml.endTag(WORD_NS, "pPr");
        }
        xml.startTag(WORD_NS, "r");
        if (title) {
            xml.startTag(WORD_NS, "rPr");
            xml.startTag(WORD_NS, "b").endTag(WORD_NS, "b");
            xml.startTag(WORD_NS, "sz").attribute(WORD_NS, "val", "36").endTag(WORD_NS, "sz");
            xml.endTag(WORD_NS, "rPr");
        }
        String[] tabs = value.split("\\t", -1);
        for (int index = 0; index < tabs.length; index++) {
            if (index > 0) xml.startTag(WORD_NS, "tab").endTag(WORD_NS, "tab");
            xml.startTag(WORD_NS, "t").attribute(XML_NS, "space", "preserve")
                    .text(validXml(tabs[index])).endTag(WORD_NS, "t");
        }
        xml.endTag(WORD_NS, "r").endTag(WORD_NS, "p");
    }

    private static String validXml(String value) {
        StringBuilder clean = new StringBuilder(value.length());
        for (int index = 0; index < value.length();) {
            int cp = value.codePointAt(index);
            if ((cp >= 0x20 && cp <= 0xD7FF) || (cp >= 0xE000 && cp <= 0xFFFD) || cp >= 0x10000) {
                clean.appendCodePoint(cp);
            } else {
                clean.append('\uFFFD');
            }
            index += Character.charCount(cp);
        }
        return clean.toString();
    }
}
