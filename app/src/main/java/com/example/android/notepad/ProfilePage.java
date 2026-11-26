package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.TextView;

import java.util.List;

final class ProfilePage {
    private final Activity activity;
    private final WorkspacePrefs prefs;
    private final FolderStore folders;
    private final TaskStore tasks;
    private final DocumentStore documents;
    private final Runnable settingsChanged;
    private final WorkspaceViews views;
    private final LinearLayout content;
    private final View root;

    ProfilePage(Activity activity, WorkspacePrefs prefs, FolderStore folders, TaskStore tasks, DocumentStore documents, Runnable settingsChanged) {
        this.activity = activity;
        this.prefs = prefs;
        this.folders = folders;
        this.tasks = tasks;
        this.documents = documents;
        this.settingsChanged = settingsChanged;
        views = new WorkspaceViews(activity);
        content = views.column();
        content.setPadding(views.dp(20), views.dp(17), views.dp(20), views.dp(24));
        root = views.scroll(content);
    }

    View root() { return root; }

    void refresh() {
        content.removeAllViews();
        LinearLayout header = views.row();
        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER);
        avatar.setBackgroundDrawable(FolderSidebar.rounded(views.color(R.color.accent_soft), views.dp(30)));
        NoteIcons.show(avatar, NoteIcons.Icon.PERSON, views.color(R.color.accent));
        header.addView(avatar, new LinearLayout.LayoutParams(views.dp(55), views.dp(55)));
        LinearLayout name = views.column();
        name.addView(views.text(prefs.name(), 24, R.color.ink, true));
        name.addView(views.text(activity.getString(R.string.profile_local), 13, R.color.muted_ink, false));
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, -2, 1f);
        nameParams.leftMargin = views.dp(12);
        header.addView(name, nameParams);
        header.addView(views.button(R.string.profile_edit, view -> editName()));
        views.append(content, header, 0);

        LinearLayout stats = views.card();
        stats.addView(views.text(activity.getString(R.string.profile_creations), 17, R.color.ink, true));
        LinearLayout columns = views.row();
        List<TaskStore.Task> currentTasks = tasks.tasks(true);
        statistic(columns, folders.count(FolderStore.ALL), R.string.tab_notes);
        statistic(columns, currentTasks.size(), R.string.tab_tasks);
        statistic(columns, documents.count(), R.string.tab_documents);
        statistic(columns, folders.tree().folders.size(), R.string.profile_folders);
        views.append(stats, columns, 10);
        views.append(content, stats, 21);

        sectionTitle(R.string.profile_data);
        LinearLayout storage = views.card();
        storage.addView(views.text(activity.getString(R.string.profile_local_storage), 16, R.color.ink, true));
        views.append(storage, views.text(activity.getString(R.string.profile_storage_detail), 13, R.color.muted_ink, false), 5);
        views.append(content, storage, 8);

        sectionTitle(R.string.tab_assistant);
        LinearLayout assistant = views.card();
        CompoundButton mini = preference(R.string.profile_mini, prefs.avatarEnabled());
        mini.setOnCheckedChangeListener((button, checked) -> {
            prefs.avatarEnabled(checked);
            settingsChanged.run();
        });
        assistant.addView(mini);
        CompoundButton voice = preference(R.string.profile_autospeak, prefs.autoSpeak());
        voice.setOnCheckedChangeListener((button, checked) -> prefs.autoSpeak(checked));
        assistant.addView(voice);
        views.append(assistant, views.button(prefs.token().isEmpty() ? R.string.profile_connect : R.string.profile_connected,
                view -> cloudSettings()), 7);
        views.append(content, assistant, 8);

        TextView attribution = views.text(activity.getString(R.string.live2d_credit), 12, R.color.faint_ink, false);
        attribution.setLineSpacing(views.dp(3), 1);
        views.append(content, attribution, 18);

        sectionTitle(R.string.profile_other);
        LinearLayout other = views.card();
        other.setPadding(views.dp(15), views.dp(4), views.dp(12), views.dp(4));
        long now = System.currentTimeMillis();
        int removed = new NoteTrash(activity).count(now) + documents.entries(true, now).size();
        views.link(other, R.string.recently_deleted, removed == 0 ? null : Integer.toString(removed),
                () -> activity.startActivity(new Intent(activity, RecentlyDeletedActivity.class)));
        views.link(other, R.string.settings, null,
                () -> activity.startActivity(new Intent(activity, NoteSettingsActivity.class)));
        views.append(content, other, 8);
    }

    private void statistic(LinearLayout row, int value, int title) {
        LinearLayout group = views.column();
        group.setGravity(Gravity.CENTER);
        group.addView(views.text(Integer.toString(value), 28, R.color.accent, true));
        group.addView(views.text(activity.getString(title), 13, R.color.muted_ink, false));
        row.addView(group, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private void sectionTitle(int title) {
        TextView caption = views.text(activity.getString(title), 14, R.color.muted_ink, true);
        caption.setPadding(views.dp(4), 0, 0, 0);
        views.append(content, caption, 18);
    }

    private CompoundButton preference(int text, boolean checked) {
        CompoundButton toggle = android.os.Build.VERSION.SDK_INT >= 14 ? new Switch(activity) : new CheckBox(activity);
        toggle.setText(text);
        toggle.setTextColor(views.color(R.color.ink));
        toggle.setMinHeight(views.dp(46));
        toggle.setChecked(checked);
        return toggle;
    }

    private void editName() {
        FolderDialogs.text(activity, R.string.profile_edit, R.string.profile_name_hint, prefs.name(), 28, value -> {
            prefs.name(value);
            refresh();
        });
    }

    private void cloudSettings() {
        LinearLayout content = views.column();
        content.setPadding(views.dp(20), 0, views.dp(20), views.dp(8));
        content.addView(views.text(activity.getString(R.string.profile_cloud_detail), 14, R.color.muted_ink, false));
        EditText host = new EditText(activity);
        host.setSingleLine(true);
        host.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        host.setHint(R.string.profile_cloud_host);
        host.setText(prefs.host());
        views.append(content, host, 7);
        EditText token = new EditText(activity);
        token.setSingleLine(true);
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setHint(R.string.profile_cloud_key);
        content.addView(token);
        AlertDialog.Builder setup = new AlertDialog.Builder(activity).setTitle(R.string.profile_cloud_title)
                .setView(views.scroll(content)).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.profile_cloud_activate, null);
        if (!prefs.token().isEmpty()) {
            setup.setNeutralButton(R.string.profile_cloud_disconnect, (dialog, which) -> {
                prefs.disconnect();
                refresh();
            });
        }
        AlertDialog dialog = setup.create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try {
                prefs.configure(host.getText().toString(), token.getText().toString().trim());
                refresh();
                dialog.dismiss();
            } catch (Exception error) {
                token.setError(activity.getString(R.string.profile_cloud_invalid));
            }
        }));
        dialog.show();
    }
}
