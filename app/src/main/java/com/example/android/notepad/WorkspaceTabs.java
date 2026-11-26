package com.example.android.notepad;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class WorkspaceTabs {
    enum Tab {
        NOTES(R.id.tab_notes, R.string.tab_notes, NoteIcons.Icon.NOTES),
        TASKS(R.id.tab_tasks, R.string.tab_tasks, NoteIcons.Icon.TASK),
        DOCUMENTS(R.id.tab_documents, R.string.tab_documents, NoteIcons.Icon.DOCUMENT),
        ASSISTANT(R.id.tab_assistant, R.string.tab_assistant, NoteIcons.Icon.MIC),
        PROFILE(R.id.tab_profile, R.string.tab_profile, NoteIcons.Icon.PERSON);

        final int id;
        final int title;
        final NoteIcons.Icon icon;

        Tab(int id, int title, NoteIcons.Icon icon) {
            this.id = id;
            this.title = title;
            this.icon = icon;
        }
    }

    interface Selection {
        void choose(Tab tab);
    }

    private final WorkspaceViews views;
    private final LinearLayout bar;

    WorkspaceTabs(Activity activity, LinearLayout bar, Selection selection) {
        this.bar = bar;
        views = new WorkspaceViews(activity);
        for (Tab tab : Tab.values()) {
            LinearLayout item = views.column();
            item.setId(tab.id);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(views.dp(62));
            ImageView icon = new ImageView(activity);
            icon.setScaleType(ImageView.ScaleType.CENTER);
            item.addView(icon, new LinearLayout.LayoutParams(views.dp(46), views.dp(29)));
            TextView label = views.text(activity.getString(tab.title), 12, R.color.muted_ink, true);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(2);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, -2);
            labelParams.topMargin = views.dp(2);
            item.addView(label, labelParams);
            item.setContentDescription(activity.getString(tab.title));
            item.setOnClickListener(view -> selection.choose(tab));
            bar.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
    }

    void select(Tab selected) {
        for (Tab tab : Tab.values()) {
            LinearLayout item = (LinearLayout) bar.findViewById(tab.id);
            ImageView icon = (ImageView) item.getChildAt(0);
            TextView text = (TextView) item.getChildAt(1);
            boolean active = tab == selected;
            int tint = views.color(active ? R.color.accent : R.color.muted_ink);
            icon.setBackgroundDrawable(active
                    ? FolderSidebar.rounded(views.color(R.color.accent_soft), views.dp(15)) : null);
            NoteIcons.show(icon, tab.icon, tint);
            text.setTextColor(tint);
            item.setSelected(active);
        }
    }
}
