package com.example.android.notepad;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.Charset;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class WorkspacePrefs {
    enum Background {
        MINT(R.string.theme_mint, R.color.paper),
        SAND(R.string.theme_sand, R.color.paper_sand),
        SKY(R.string.theme_sky, R.color.paper_sky),
        LAVENDER(R.string.theme_lavender, R.color.paper_lavender);

        final int label;
        final int color;

        Background(int label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    private static final String KEY_ALIAS = "notepad_cloud";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static String sessionSecret = "";
    private final Context context;
    private final SharedPreferences prefs;

    WorkspacePrefs(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences("workspace", Context.MODE_PRIVATE);
    }

    String avatar() { return prefs.getString("avatar", "Wanko"); }
    void avatar(String value) { prefs.edit().putString("avatar", value).apply(); }
    String name() { return prefs.getString("nickname", "NotePad 用户"); }
    void name(String value) { if (!value.isEmpty()) prefs.edit().putString("nickname", value).apply(); }
    boolean avatarEnabled() { return prefs.getBoolean("mini_avatar", true); }
    void avatarEnabled(boolean value) { prefs.edit().putBoolean("mini_avatar", value).apply(); }
    boolean autoSpeak() { return prefs.getBoolean("assistant_speaks", true); }
    void autoSpeak(boolean value) { prefs.edit().putBoolean("assistant_speaks", value).apply(); }
    boolean hideLocked() { return prefs.getBoolean("hide_locked", false); }
    void hideLocked(boolean value) { prefs.edit().putBoolean("hide_locked", value).apply(); }
    boolean cardSkin() { return prefs.getBoolean("note_skin", false); }
    void cardSkin(boolean value) { prefs.edit().putBoolean("note_skin", value).apply(); }
    boolean showWords() { return prefs.getBoolean("show_words", true); }
    void showWords(boolean value) { prefs.edit().putBoolean("show_words", value).apply(); }
    int fontSize() { return prefs.getInt("note_font_size", 16); }
    void fontSize(int value) { prefs.edit().putInt("note_font_size", value).apply(); }
    boolean hideDone() { return prefs.getBoolean("hide_done", false); }
    void hideDone(boolean value) { prefs.edit().putBoolean("hide_done", value).apply(); }

    NoteStore.Order noteOrder() {
        String name = prefs.getString("note_order", null);
        if (name == null) {
            name = context.getSharedPreferences(NotesList.class.getSimpleName(), Context.MODE_PRIVATE)
                    .getString("note_order", null);
        }
        return NoteStore.Order.fromName(name);
    }

    void noteOrder(NoteStore.Order value) {
        prefs.edit().putString("note_order", value.name()).apply();
    }

    Background background() {
        String name = prefs.getString("theme_background", "");
        for (Background option : Background.values()) {
            if (option.name().equals(name)) return option;
        }
        return Background.MINT;
    }

    void background(Background value) {
        prefs.edit().putString("theme_background", value.name()).apply();
    }

    int paperColor() {
        return context.getResources().getColor(background().color);
    }

    String host() { return prefs.getString("dashscope_host", "dashscope.aliyuncs.com"); }

    String token() {
        if (Build.VERSION.SDK_INT < 23) {
            return sessionSecret;
        }
        String encrypted = prefs.getString("dashscope_ciphertext", "");
        if (encrypted.isEmpty()) return "";
        try {
            String[] fields = encrypted.split(":", 2);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(fields[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(fields[1], Base64.NO_WRAP)), UTF8);
        } catch (Exception error) {
            return "";
        }
    }

    void configure(String host, String token) throws Exception {
        String domain = host.trim().toLowerCase(java.util.Locale.ROOT);
        if (!domain.matches("dashscope(?:-intl)?\\.aliyuncs\\.com|[a-z0-9-]+\\.[a-z0-9-]+\\.maas\\.aliyuncs\\.com")) {
            throw new IllegalArgumentException("Invalid DashScope host");
        }
        if (token.length() < 10 || token.length() > 256 || token.matches("(?s).*\\s.*")) {
            throw new IllegalArgumentException("Invalid token");
        }
        SharedPreferences.Editor update = prefs.edit().putString("dashscope_host", domain);
        if (Build.VERSION.SDK_INT >= 23) {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            String encoded = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                    + Base64.encodeToString(cipher.doFinal(token.getBytes(UTF8)), Base64.NO_WRAP);
            update.putString("dashscope_ciphertext", encoded);
        } else {
            sessionSecret = token;
        }
        update.apply();
    }

    void disconnect() {
        sessionSecret = "";
        prefs.edit().remove("dashscope_ciphertext").apply();
    }

    private static synchronized SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) {
            return (SecretKey) store.getKey(KEY_ALIAS, null);
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return generator.generateKey();
    }
}
