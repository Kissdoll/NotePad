package com.example.android.notepad;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;

public final class AvatarGalleryActivity extends Activity {
    private NoteAvatar preview;
    private WorkspacePrefs prefs;
    private Spinner choices;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WorkspaceViews views = new WorkspaceViews(this);
        prefs = new WorkspacePrefs(this);
        LinearLayout page = views.column();
        page.setBackgroundColor(prefs.paperColor());
        page.addView(views.pageHeader(R.string.settings_avatar_gallery, this::finish));
        LinearLayout content = views.column();
        content.setPadding(views.dp(20), views.dp(7), views.dp(20), views.dp(24));
        page.addView(views.scroll(content), new LinearLayout.LayoutParams(-1, 0, 1));

        preview = new NoteAvatar(this, false);
        preview.setBackgroundResource(R.drawable.assistant_stage);
        content.addView(preview, new LinearLayout.LayoutParams(-1, views.dp(240)));
        views.append(content, views.text(getString(R.string.avatar_gallery_description), 14, R.color.muted_ink, false), 12);

        LinearLayout row = views.row();
        choices = new Spinner(this, Spinner.MODE_DROPDOWN);
        choices.setContentDescription(getString(R.string.avatar_change));
        ArrayAdapter<CharSequence> names = ArrayAdapter.createFromResource(this, R.array.assistant_avatars,
                android.R.layout.simple_spinner_item);
        names.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        choices.setAdapter(names);
        String selected = state == null ? prefs.avatar() : state.getString("selected", prefs.avatar());
        choices.setSelection(Live2DModels.indexOf(selected));
        choices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                preview.setModel(Live2DModels.idAt(position));
            }

            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        row.addView(choices, new LinearLayout.LayoutParams(0, views.dp(48), 1f));
        Button apply = views.button(R.string.avatar_use, view -> {
            prefs.avatar(Live2DModels.idAt(choices.getSelectedItemPosition()));
            FolderDialogs.feedback(this, R.string.avatar_applied);
            finish();
        });
        apply.setBackgroundResource(R.drawable.note_button_primary);
        apply.setTextColor(views.color(R.color.surface));
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-2, views.dp(48));
        action.leftMargin = views.dp(12);
        row.addView(apply, action);
        views.append(content, row, 12);
        views.append(content, views.text(getString(R.string.live2d_credit), 12, R.color.faint_ink, false), 12);
        setContentView(page);
        preview.setModel(Live2DModels.idAt(choices.getSelectedItemPosition()));
    }

    @Override protected void onResume() { super.onResume(); preview.setActive(true); }
    @Override protected void onPause() { preview.setActive(false); super.onPause(); }
    @Override protected void onDestroy() { preview.release(); super.onDestroy(); }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putString("selected", Live2DModels.idAt(choices.getSelectedItemPosition()));
        super.onSaveInstanceState(state);
    }
}
