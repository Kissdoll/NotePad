package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.graphics.Paint;
import android.text.InputFilter;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

final class TaskPage {
    private final Activity activity;
    private final WorkspaceViews views;
    private final TaskStore store;
    private final WorkspacePrefs prefs;
    private final TextView total;
    private final LinearLayout content;
    private final LinearLayout rows;
    private final View empty;
    private final View clearSearch;
    private String filter = "";
    private boolean deadlineFirst;

    TaskPage(Activity activity, TaskStore store) {
        this.activity = activity;
        this.store = store;
        prefs = new WorkspacePrefs(activity);
        views = new WorkspaceViews(activity);
        deadlineFirst = activity.getPreferences(Activity.MODE_PRIVATE).getBoolean("tasks_deadline_first", true);
        content = views.column();
        total = views.text("", 13, R.color.muted_ink, false);
        LinearLayout heading = views.heading(R.string.tab_tasks, total, NoteIcons.Icon.TASK);
        addHeaderButton(heading, views.icon(R.drawable.ic_note_sort, R.string.task_sort, ignored -> sort()));
        addHeaderButton(heading, views.icon(R.drawable.ic_note_search, R.string.task_search, ignored -> search()));
        content.addView(heading);
        clearSearch = views.button(R.string.task_clear_search, view -> {
            filter = "";
            refresh();
        });
        LinearLayout.LayoutParams filterParams = new LinearLayout.LayoutParams(-2, -2);
        filterParams.setMargins(views.dp(20), 0, views.dp(20), views.dp(8));
        content.addView(clearSearch, filterParams);

        FrameLayout body = new FrameLayout(activity);
        content.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        rows = views.column();
        rows.setPadding(views.dp(20), 0, views.dp(20), views.dp(90));
        body.addView(views.scroll(rows), new FrameLayout.LayoutParams(-1, -1));
        empty = views.empty(NoteIcons.Icon.TASK, R.string.task_empty);
        body.addView(empty, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        ImageButton add = views.icon(R.drawable.ic_note_add, R.string.task_add, view -> edit(null));
        add.setBackgroundResource(R.drawable.note_fab);
        FrameLayout.LayoutParams addParams = new FrameLayout.LayoutParams(views.dp(58), views.dp(58),
                Gravity.RIGHT | Gravity.BOTTOM);
        addParams.setMargins(0, 0, views.dp(22), views.dp(20));
        body.addView(add, addParams);
    }

    View root() {
        return content;
    }

    private void addHeaderButton(LinearLayout heading, View button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(views.dp(48), views.dp(48));
        params.leftMargin = views.dp(8);
        heading.addView(button, params);
    }

    void refresh() {
        List<TaskStore.Task> tasks = store.tasks(deadlineFirst);
        int pending = 0;
        int matches = 0;
        boolean completedHeading = false;
        String keyword = filter.toLowerCase(Locale.ROOT);
        rows.removeAllViews();
        boolean hideDone = prefs.hideDone();
        for (TaskStore.Task task : tasks) {
            if (!task.done) {
                pending++;
            }
            if ((!hideDone || !task.done) && task.title.toLowerCase(Locale.ROOT).contains(keyword)) {
                if (task.done && !completedHeading) {
                    views.append(rows, views.text(activity.getString(R.string.task_completed_group),
                            14, R.color.muted_ink, true), 15);
                    completedHeading = true;
                }
                views.append(rows, taskCard(task), matches++ == 0 ? 0 : 8);
            }
        }
        total.setText(activity.getString(R.string.task_count, pending));
        empty.setVisibility(matches == 0 ? View.VISIBLE : View.GONE);
        clearSearch.setVisibility(filter.isEmpty() ? View.GONE : View.VISIBLE);
        if (!filter.isEmpty() && matches == 0) {
            ((TextView) ((LinearLayout) empty).getChildAt(1)).setText(R.string.empty_results);
        } else {
            ((TextView) ((LinearLayout) empty).getChildAt(1)).setText(R.string.task_empty);
        }
    }

    private View taskCard(TaskStore.Task task) {
        LinearLayout row = views.row();
        row.setBackgroundResource(R.drawable.note_surface);
        row.setPadding(views.dp(8), views.dp(7), views.dp(11), views.dp(7));
        CheckBox check = new CheckBox(activity);
        check.setChecked(task.done);
        check.setContentDescription(activity.getString(task.done ? R.string.task_reopen : R.string.task_finish, task.title));
        check.setOnCheckedChangeListener((button, checked) -> FolderDialogs.attempt(activity, () -> {
            store.complete(task, checked);
            refresh();
        }));
        row.addView(check, new LinearLayout.LayoutParams(views.dp(48), views.dp(48)));
        LinearLayout text = views.column();
        TextView title = views.text(task.title, 17, R.color.ink, true);
        if (task.done) {
            title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        text.addView(title);
        if (task.due > 0) {
            text.addView(views.text(date(task.due), 13, R.color.muted_ink, false));
        }
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView more = views.text("⋯", 24, R.color.accent, true);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription(activity.getString(R.string.more_actions));
        more.setOnClickListener(view -> taskMenu(task));
        row.addView(more, new LinearLayout.LayoutParams(views.dp(44), views.dp(48)));
        row.setOnClickListener(ignored -> edit(task));
        return row;
    }

    private void taskMenu(TaskStore.Task task) {
        int[] actions = {R.string.task_edit, R.string.task_delete};
        String[] labels = {activity.getString(actions[0]), activity.getString(actions[1])};
        new AlertDialog.Builder(activity).setTitle(task.title).setItems(labels, (dialog, index) -> {
            if (index == 0) {
                edit(task);
            } else {
                new AlertDialog.Builder(activity).setTitle(R.string.task_delete)
                        .setMessage(task.title).setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.remove_note, (confirmation, which) ->
                                FolderDialogs.attempt(activity, () -> {
                                    store.delete(task);
                                    refresh();
                                })).show();
            }
        }).show();
    }

    private void edit(TaskStore.Task task) {
        EditText input = new EditText(activity);
        input.setSingleLine();
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        input.setHint(R.string.task_hint);
        input.setText(task == null ? "" : task.title);
        long[] due = {task == null ? 0 : task.due};
        LinearLayout fields = views.column();
        fields.setPadding(views.dp(21), 0, views.dp(21), 0);
        fields.addView(input);
        LinearLayout dateControls = views.row();
        Button choose = views.button(R.string.task_due, ignored -> chooseDate(due, dateControls));
        if (due[0] != 0) {
            choose.setText(date(due[0]));
        }
        dateControls.addView(choose, new LinearLayout.LayoutParams(0, -2, 1f));
        Button clear = views.button(R.string.task_no_due, view -> {
            due[0] = 0;
            choose.setText(R.string.task_due);
        });
        dateControls.addView(clear);
        views.append(fields, dateControls, 8);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(task == null ? R.string.task_add : R.string.task_edit)
                .setView(fields).setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save_note, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String title = input.getText().toString().trim();
            if (title.isEmpty()) {
                input.setError(activity.getString(R.string.task_hint));
                return;
            }
            if (FolderDialogs.attempt(activity, () -> store.save(task, title, due[0]))) {
                dialog.dismiss();
                refresh();
            }
        }));
        dialog.show();
    }

    private void chooseDate(long[] due, LinearLayout controls) {
        Calendar initial = Calendar.getInstance();
        if (due[0] > 0) {
            initial.setTimeInMillis(due[0]);
        }
        new DatePickerDialog(activity, (view, year, month, day) -> {
            Calendar selected = Calendar.getInstance();
            selected.clear();
            selected.set(year, month, day, 23, 59, 59);
            due[0] = selected.getTimeInMillis();
            ((Button) controls.getChildAt(0)).setText(date(due[0]));
        }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)).show();
    }

    private CharSequence date(long timestamp) {
        return DateFormat.format(activity.getString(R.string.task_date_pattern), timestamp);
    }

    private void search() {
        FolderDialogs.text(activity, R.string.task_search, R.string.task_search_hint, filter, 160, value -> {
            filter = value;
            refresh();
        });
    }

    private void sort() {
        String[] choices = {activity.getString(R.string.task_deadline_first), activity.getString(R.string.task_newest_first)};
        new AlertDialog.Builder(activity).setTitle(R.string.task_sort)
                .setSingleChoiceItems(choices, deadlineFirst ? 0 : 1, (dialog, which) -> {
                    deadlineFirst = which == 0;
                    activity.getPreferences(Activity.MODE_PRIVATE).edit().putBoolean("tasks_deadline_first", deadlineFirst).apply();
                    dialog.dismiss();
                    refresh();
                }).setNegativeButton(R.string.cancel, null).show();
    }
}
