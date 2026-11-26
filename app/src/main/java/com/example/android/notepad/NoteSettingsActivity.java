package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;

public final class NoteSettingsActivity extends Activity {
    private static final int[] SIZES = {14, 16, 18, 20, 22, 24};
    private WorkspacePrefs prefs;
    private WorkspaceViews views;
    private LinearLayout page;
    private LinearLayout content;

    private interface Toggle {
        void change(boolean enabled);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new WorkspacePrefs(this);
        views = new WorkspaceViews(this);
        page = views.column();
        page.addView(views.pageHeader(R.string.settings, this::finish));
        content = views.column();
        content.setPadding(views.dp(20), 0, views.dp(20), views.dp(27));
        page.addView(views.scroll(content), new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(page);
        render();
    }

    private void render() {
        page.setBackgroundColor(prefs.paperColor());
        content.removeAllViews();
        LinearLayout notes = group(R.string.settings_note_preferences);
        views.link(notes, R.string.select_order, getString(prefs.noteOrder().label), this::noteOrder);
        views.link(notes, R.string.settings_locked_display, getString(lockedDisplayLabel()), this::lockedDisplay);
        toggle(notes, R.string.settings_card_skin, prefs.cardSkin(), prefs::cardSkin);
        toggle(notes, R.string.settings_show_words, prefs.showWords(), prefs::showWords);
        views.link(notes, R.string.settings_font_size, prefs.fontSize() + " sp", this::fontSize);

        LinearLayout appearance = group(R.string.settings_appearance);
        views.link(appearance, R.string.settings_background, getString(prefs.background().label), this::background);

        LinearLayout tasks = group(R.string.tab_tasks);
        toggle(tasks, R.string.settings_hide_done, prefs.hideDone(), prefs::hideDone);

        LinearLayout other = group(R.string.profile_other);
        views.link(other, R.string.settings_storage, null, () -> info(R.string.settings_storage, R.string.settings_storage_detail));
        views.link(other, R.string.settings_features, null, () -> info(R.string.settings_features, R.string.settings_features_detail));
        views.link(other, R.string.settings_help, null, () -> info(R.string.settings_help, R.string.settings_help_detail));
        views.link(other, R.string.settings_avatar_gallery, null,
                () -> startActivity(new Intent(this, AvatarGalleryActivity.class)));
        views.link(other, R.string.settings_about, null, this::about);
    }

    private LinearLayout group(int title) {
        views.append(content, views.text(getString(title), 14, R.color.muted_ink, true), 14);
        LinearLayout section = views.card();
        section.setPadding(views.dp(15), views.dp(4), views.dp(12), views.dp(4));
        views.append(content, section, 8);
        return section;
    }

    private void toggle(LinearLayout section, int label, boolean current, Toggle onChange) {
        views.divider(section);
        CompoundButton button = Build.VERSION.SDK_INT >= 14 ? new Switch(this) : new CheckBox(this);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(views.color(R.color.ink));
        button.setChecked(current);
        button.setMinHeight(views.dp(54));
        button.setOnCheckedChangeListener((view, checked) -> onChange.change(checked));
        section.addView(button, new LinearLayout.LayoutParams(-1, -2));
    }

    private void lockedDisplay() {
        String[] choices = {getString(R.string.settings_locked_placeholders), getString(R.string.settings_locked_hidden)};
        new AlertDialog.Builder(this).setTitle(R.string.settings_locked_display)
                .setSingleChoiceItems(choices, prefs.hideLocked() ? 1 : 0, (dialog, index) -> {
                    prefs.hideLocked(index == 1);
                    dialog.dismiss();
                    render();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private int lockedDisplayLabel() {
        return prefs.hideLocked() ? R.string.settings_locked_hidden : R.string.settings_locked_placeholders;
    }

    private void noteOrder() {
        NoteStore.Order[] orders = NoteStore.Order.values();
        String[] labels = new String[orders.length];
        for (int i = 0; i < orders.length; i++) labels[i] = getString(orders[i].label);
        new AlertDialog.Builder(this).setTitle(R.string.select_order)
                .setSingleChoiceItems(labels, prefs.noteOrder().ordinal(), (dialog, index) -> {
                    prefs.noteOrder(orders[index]);
                    dialog.dismiss();
                    render();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void background() {
        WorkspacePrefs.Background[] backgrounds = WorkspacePrefs.Background.values();
        String[] labels = new String[backgrounds.length];
        for (int i = 0; i < backgrounds.length; i++) labels[i] = getString(backgrounds[i].label);
        new AlertDialog.Builder(this).setTitle(R.string.settings_background)
                .setSingleChoiceItems(labels, prefs.background().ordinal(), (dialog, index) -> {
                    prefs.background(backgrounds[index]);
                    dialog.dismiss();
                    render();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void fontSize() {
        String[] choices = new String[SIZES.length];
        int selected = 0;
        for (int index = 0; index < SIZES.length; index++) {
            choices[index] = SIZES[index] + " sp";
            if (SIZES[index] == prefs.fontSize()) selected = index;
        }
        new AlertDialog.Builder(this).setTitle(R.string.settings_font_size)
                .setSingleChoiceItems(choices, selected, (dialog, index) -> {
                    prefs.fontSize(SIZES[index]);
                    dialog.dismiss();
                    render();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void info(int title, int description) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(description)
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private void about() {
        String version = "1.0";
        try {
            String installed = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (installed != null) version = installed;
        } catch (PackageManager.NameNotFoundException ignored) {}
        new AlertDialog.Builder(this).setTitle(R.string.settings_about)
                .setMessage(getString(R.string.settings_about_detail, version))
                .setPositiveButton(android.R.string.ok, null).show();
    }
}
