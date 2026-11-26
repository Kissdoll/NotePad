package com.example.android.notepad;

import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.io.IOException;

final class NoteAvatar extends FrameLayout {
    private static final String ORIGIN = "https://notepad-avatar.invalid/";
    private final boolean compact;
    private WebView web;
    private String model;
    private boolean active;
    private boolean speaking;

    NoteAvatar(Context context, boolean compact) {
        super(context);
        this.compact = compact;
        TextView fallback = new WorkspaceViews(context).text("✦", 23, R.color.accent, true);
        fallback.setGravity(Gravity.CENTER);
        addView(fallback, new FrameLayout.LayoutParams(-1, -1));
    }

    void setModel(String name) {
        String next = Live2DModels.supported(name);
        if (next.equals(model)) {
            return;
        }
        model = next;
        if (web == null && Build.VERSION.SDK_INT >= 21) {
            try {
                web = new WebView(getContext());
                web.setBackgroundColor(Color.TRANSPARENT);
                web.getSettings().setJavaScriptEnabled(true);
                web.getSettings().setAllowFileAccess(false);
                web.getSettings().setAllowContentAccess(false);
                web.getSettings().setBlockNetworkLoads(true);
                web.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                web.setWebChromeClient(new WebChromeClient() {
                    @Override
                    public boolean onConsoleMessage(ConsoleMessage message) {
                        if (message.message().startsWith("NotePad Live2D")) {
                            Log.d("NoteAvatar", message.message());
                        }
                        return true;
                    }
                });
                web.setWebViewClient(new WebViewClient() {
                    @Override
                    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                        return asset(request.getUrl().toString());
                    }

                    @Override
                    public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
                        return asset(url);
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, String url) {
                        return true;
                    }

                    @Override
                    public void onPageFinished(WebView view, String url) {
                        applyState();
                    }
                });
                addView(web, new FrameLayout.LayoutParams(-1, -1));
                getChildAt(0).setVisibility(GONE);
            } catch (RuntimeException error) {
                Log.w("NoteAvatar", "WebView unavailable", error);
                web = null;
            }
        }
        if (web != null) {
            web.loadUrl(ORIGIN + "avatar.html?model=" + model + "&size=" + (compact ? "mini" : "stage"));
        }
    }

    void setActive(boolean value) {
        active = value;
        if (web != null) {
            if (value) {
                web.onResume();
            } else {
                web.onPause();
            }
        }
        applyState();
    }

    void setSpeaking(boolean value) {
        speaking = value;
        applyState();
    }

    private void applyState() {
        if (web != null && Build.VERSION.SDK_INT >= 19) {
            web.evaluateJavascript("window.noteAvatar && (noteAvatar.visible(" + active
                    + "),noteAvatar.speak(" + speaking + "))", null);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return compact || super.onInterceptTouchEvent(event);
    }

    void release() {
        if (web != null) {
            removeView(web);
            web.destroy();
            web = null;
        }
    }

    private WebResourceResponse asset(String url) {
        Uri uri = Uri.parse(url);
        String path = uri.getPath();
        if (!url.startsWith(ORIGIN) || path == null || !path.matches("/[a-zA-Z0-9_./-]+") || path.contains("..")) {
            return blocked();
        }
        String type = "application/octet-stream";
        if (path.endsWith(".html")) type = "text/html";
        if (path.endsWith(".css")) type = "text/css";
        if (path.endsWith(".js")) type = "application/javascript";
        if (path.endsWith(".json")) type = "application/json";
        if (path.endsWith(".png")) type = "image/png";
        try {
            return new WebResourceResponse(type, type.equals("image/png") || type.equals("application/octet-stream")
                    ? null : "UTF-8", getContext().getAssets().open("live2d" + path));
        } catch (IOException ignored) {
            return blocked();
        }
    }

    private static WebResourceResponse blocked() {
        return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
    }
}
