package com.example.android.notepad;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Xml;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class DocumentViewerActivity extends Activity {
    private static final String WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final int TEXT_LIMIT = 240_000;
    private static final int PACKAGE_LIMIT = 4 * 1024 * 1024;
    private static final ExecutorService READS = Executors.newSingleThreadExecutor();

    static void open(Activity activity, DocumentStore.Entry document) {
        DocumentStore.Kind kind = document.kind();
        boolean preview = kind == DocumentStore.Kind.TEXT || kind == DocumentStore.Kind.MARKDOWN
                || (kind == DocumentStore.Kind.WORD && isDocx(document.name, document.mime));
        if (preview) {
            activity.startActivity(new Intent(activity, DocumentViewerActivity.class).setData(document.uri)
                    .putExtra("name", document.name).putExtra("mime", document.mime));
        } else {
            external(activity, document.uri, document.mime);
        }
    }

    static void external(Activity activity, Uri uri, String mime) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException | SecurityException error) {
            FolderDialogs.feedback(activity, R.string.document_unavailable);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent request = getIntent();
        Uri uri = request.getData();
        String name = request.getStringExtra("name");
        String mime = request.getStringExtra("mime");
        if (uri == null || name == null || mime == null) {
            finish();
            return;
        }
        WorkspaceViews views = new WorkspaceViews(this);
        LinearLayout page = views.column();
        page.setBackgroundColor(new WorkspacePrefs(this).paperColor());
        page.addView(views.pageHeader(R.string.tab_documents, this::finish));
        LinearLayout content = views.column();
        content.setPadding(views.dp(20), views.dp(8), views.dp(20), views.dp(30));
        views.append(content, views.text(name, 21, R.color.ink, true), 0);
        views.append(content, views.button(R.string.document_open_external, view -> external(this, uri, mime)), 10);
        LinearLayout card = views.card();
        TextView body = views.text(getString(R.string.document_reading), 16, R.color.ink, false);
        body.setTextIsSelectable(true);
        body.setLineSpacing(views.dp(4), 1f);
        card.addView(body);
        views.append(content, card, 14);
        page.addView(views.scroll(content), new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        READS.execute(() -> {
            CharSequence text;
            try (InputStream stream = getContentResolver().openInputStream(uri)) {
                if (stream == null) throw new IOException("Missing file");
                text = isDocx(name, mime) ? wordText(stream) : plainText(stream);
            } catch (Exception error) {
                text = getString(R.string.document_unavailable);
            }
            CharSequence answer = text;
            runOnUiThread(() -> {
                if (!isFinishing()) body.setText(answer);
            });
        });
    }

    private String plainText(InputStream stream) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        while (bytes.size() < TEXT_LIMIT) {
            int read = stream.read(buffer, 0, Math.min(buffer.length, TEXT_LIMIT - bytes.size()));
            if (read == -1) break;
            bytes.write(buffer, 0, read);
        }
        String decoded = new String(bytes.toByteArray(), Charset.forName("UTF-8"));
        return bytes.size() == TEXT_LIMIT ? decoded + "\n\n" + getString(R.string.document_preview_limit) : decoded;
    }

    private String wordText(InputStream stream) throws Exception {
        try (ZipInputStream zip = new ZipInputStream(stream)) {
            ZipEntry entry;
            byte[] buffer = new byte[4096];
            int total = 0;
            // Also count skipped entries so an imported ZIP cannot inflate unbounded data.
            while ((entry = zip.getNextEntry()) != null) {
                boolean main = "word/document.xml".equals(entry.getName());
                ByteArrayOutputStream xml = main ? new ByteArrayOutputStream() : null;
                for (int read; (read = zip.read(buffer)) != -1;) {
                    total += read;
                    if (total > PACKAGE_LIMIT) throw new IOException("Preview exceeds package limit");
                    if (main) xml.write(buffer, 0, read);
                }
                if (main) return paragraphs(xml.toByteArray());
            }
        }
        throw new IOException("Word document has no main part");
    }

    private String paragraphs(byte[] content) throws Exception {
        XmlPullParser xml = Xml.newPullParser();
        xml.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        xml.setInput(new ByteArrayInputStream(content), null);
        StringBuilder text = new StringBuilder();
        for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
            if (!WORD_NS.equals(xml.getNamespace())) continue;
            if (event == XmlPullParser.START_TAG) {
                String tag = xml.getName();
                if ("t".equals(tag)) text.append(xml.nextText());
                else if ("br".equals(tag)) text.append('\n');
                else if ("tab".equals(tag)) text.append('\t');
            } else if (event == XmlPullParser.END_TAG && "p".equals(xml.getName())) {
                text.append('\n');
            }
            if (text.length() >= TEXT_LIMIT) {
                return text.substring(0, TEXT_LIMIT) + "\n\n" + getString(R.string.document_preview_limit);
            }
        }
        return text.toString();
    }

    private static boolean isDocx(String name, String mime) {
        return name.toLowerCase(Locale.ROOT).endsWith(".docx") || mime.contains("wordprocessingml");
    }
}
