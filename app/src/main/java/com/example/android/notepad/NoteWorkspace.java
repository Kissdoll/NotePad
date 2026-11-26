package com.example.android.notepad;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import static com.example.android.notepad.WorkspaceTabs.Tab;

final class NoteWorkspace {
    private final Activity activity;
    private final NoteStore notes;
    private final FolderStore folders;
    private final TaskStore tasks;
    private final DocumentStore documentStore;
    private final WorkspacePrefs prefs;
    private final WorkspaceTabs tabs;
    private final FrameLayout pages;
    private final View notesPage;
    private final View notesList;
    private final int defaultListBottomPadding;
    private final int avatarListBottomPadding;
    private final NoteAvatar miniature;
    private TaskPage taskPage;
    private DocumentsPage documentsPage;
    private AssistantPage assistantPage;
    private ProfilePage profilePage;
    private Tab selected = Tab.NOTES;
    private boolean foreground;
    private boolean selecting;
    private Runnable pendingVoiceResult;

    NoteWorkspace(Activity activity, NoteStore notes, FolderStore folders, String initial) {
        this.activity = activity;
        this.notes = notes;
        this.folders = folders;
        tasks = TaskStore.get(activity);
        documentStore = new DocumentStore(activity);
        prefs = new WorkspacePrefs(activity);
        pages = (FrameLayout) activity.findViewById(R.id.workspace_pages);
        notesPage = activity.findViewById(R.id.notes_main);
        notesList = activity.findViewById(android.R.id.list);
        defaultListBottomPadding = notesList.getPaddingBottom();
        tabs = new WorkspaceTabs(activity, (LinearLayout) activity.findViewById(R.id.workspace_tabs), this::show);

        WorkspaceViews views = new WorkspaceViews(activity);
        miniature = new NoteAvatar(activity, true);
        miniature.setId(R.id.home_assistant);
        miniature.setContentDescription(activity.getString(R.string.quick_note));
        miniature.setOnClickListener(view -> {
            show(Tab.ASSISTANT);
            assistantPage.startQuickNote();
        });
        int avatarSize = views.dp(104);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(avatarSize, avatarSize,
                Gravity.BOTTOM | Gravity.LEFT);
        params.setMargins(views.dp(20), 0, 0, views.dp(14));
        avatarListBottomPadding = Math.max(defaultListBottomPadding, avatarSize + params.bottomMargin + views.dp(6));
        ((FrameLayout) activity.findViewById(R.id.notes_body)).addView(miniature, params);
        for (Tab tab : Tab.values()) {
            if (tab.name().equals(initial)) {
                show(tab);
                return;
            }
        }
        show(Tab.NOTES);
    }

    private void show(Tab tab) {
        if (selected != tab && assistantPage != null && selected == Tab.ASSISTANT) {
            assistantPage.active(false);
            assistantPage.dictating(false);
            pendingVoiceResult = null;
        }
        selected = tab;
        tabs.select(tab);
        notesPage.setVisibility(tab == Tab.NOTES ? View.VISIBLE : View.GONE);
        if (tab == Tab.TASKS && taskPage == null) {
            taskPage = new TaskPage(activity, tasks);
            attach(taskPage.root());
        }
        if (tab == Tab.DOCUMENTS && documentsPage == null) {
            documentsPage = new DocumentsPage(activity, documentStore);
            attach(documentsPage.root());
        }
        if (tab == Tab.ASSISTANT && assistantPage == null) {
            assistantPage = new AssistantPage(activity, new AssistantEngine(notes, folders, tasks), prefs);
            attach(assistantPage.root());
        }
        if (tab == Tab.PROFILE && profilePage == null) {
            profilePage = new ProfilePage(activity, prefs, folders, tasks, documentStore, this::refreshMiniature);
            attach(profilePage.root());
        }
        if (taskPage != null) taskPage.root().setVisibility(tab == Tab.TASKS ? View.VISIBLE : View.GONE);
        if (documentsPage != null) documentsPage.root().setVisibility(tab == Tab.DOCUMENTS ? View.VISIBLE : View.GONE);
        if (assistantPage != null) assistantPage.root().setVisibility(tab == Tab.ASSISTANT ? View.VISIBLE : View.GONE);
        if (profilePage != null) profilePage.root().setVisibility(tab == Tab.PROFILE ? View.VISIBLE : View.GONE);
        refresh();
    }

    private void attach(View view) {
        pages.addView(view, new FrameLayout.LayoutParams(-1, -1));
    }

    String selectedTab() { return selected.name(); }

    boolean back() {
        if (selected == Tab.NOTES) return false;
        show(Tab.NOTES);
        return true;
    }

    void foreground(boolean value) {
        foreground = value;
        refresh();
        if (value && pendingVoiceResult != null) {
            Runnable result = pendingVoiceResult;
            pendingVoiceResult = null;
            result.run();
        }
    }

    private void refresh() {
        refreshMiniature();
        if (assistantPage != null) assistantPage.active(foreground && selected == Tab.ASSISTANT);
        if (foreground && selected == Tab.TASKS) taskPage.refresh();
        if (documentsPage != null) documentsPage.active(foreground && selected == Tab.DOCUMENTS);
        if (foreground && selected == Tab.PROFILE) profilePage.refresh();
    }

    void selecting(boolean value) {
        selecting = value;
        activity.findViewById(R.id.workspace_tabs).setVisibility(value ? View.GONE : View.VISIBLE);
        refreshMiniature();
    }

    private void refreshMiniature() {
        boolean visible = selected == Tab.NOTES && !selecting && prefs.avatarEnabled();
        int bottomPadding = visible ? avatarListBottomPadding : defaultListBottomPadding;
        if (notesList.getPaddingBottom() != bottomPadding) {
            notesList.setPadding(notesList.getPaddingLeft(), notesList.getPaddingTop(),
                    notesList.getPaddingRight(), bottomPadding);
        }
        miniature.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) miniature.setModel(prefs.avatar());
        miniature.setActive(visible && foreground);
    }

    void recognition(int result, Intent data) {
        dispatchVoiceResult(() -> assistantPage.recognition(result, data));
    }

    void permission(boolean available) {
        dispatchVoiceResult(() -> assistantPage.permission(available));
    }

    private void dispatchVoiceResult(Runnable result) {
        if (selected == Tab.ASSISTANT && assistantPage != null) {
            if (foreground) result.run();
            else pendingVoiceResult = result;
        }
    }

    boolean dictating() { return selected == Tab.ASSISTANT && assistantPage != null && assistantPage.dictating(); }

    void restoreDictation(boolean value) {
        if (assistantPage != null) assistantPage.dictating(value);
    }

    boolean documentResult(int request, int result, Intent data) {
        return documentsPage != null && documentsPage.result(request, result, data);
    }

    void destroy() {
        if (documentsPage != null) documentsPage.destroy();
        miniature.release();
        if (assistantPage != null) assistantPage.destroy();
    }
}
