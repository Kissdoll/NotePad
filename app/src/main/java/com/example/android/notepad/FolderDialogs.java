package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.database.SQLException;
import android.database.sqlite.SQLiteConstraintException;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

final class FolderDialogs {
    static final int[] COLORS = {0xFF43846B, 0xFF3984AD, 0xFFAC6C27, 0xFF8064A6, 0xFFBB6467, 0xFF67736D};

    interface Selection {
        void select(long id);
    }

    interface Edit {
        void apply(String value);
    }

    private FolderDialogs() {}

    static int color(int index) {
        return COLORS[index >= 0 && index < COLORS.length ? index : 0];
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static void name(Activity activity, int title, String initial, Edit save) {
        text(activity, title, R.string.folder_name, initial, FolderStore.NAME_LIMIT, value -> {
            if (value.isEmpty()) {
                throw new IllegalArgumentException();
            }
            save.apply(value);
        });
    }

    static void text(Activity activity, int title, int hint, String initial, int limit, Edit save) {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        input.setText(initial);
        input.selectAll();
        FrameLayout container = new FrameLayout(activity);
        int margin = dp(activity, 24);
        container.setPadding(margin, dp(activity, 6), margin, 0);
        container.addView(input, new FrameLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(title).setView(container)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save_note, null).create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                try {
                    save.apply(input.getText().toString().trim());
                    dialog.dismiss();
                } catch (SQLiteConstraintException error) {
                    input.setError(activity.getString(R.string.folder_duplicate));
                } catch (IllegalArgumentException error) {
                    input.setError(activity.getString(R.string.folder_invalid));
                } catch (SQLException error) {
                    feedback(activity, R.string.save_failed);
                }
            });
            input.requestFocus();
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
    }

    static void choose(Activity activity, FolderStore store, int title, long current, long moving,
            Selection callback) {
        FolderStore.Tree tree = store.tree();
        List<Long> ids = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        ids.add(FolderStore.ROOT);
        labels.add(activity.getString(moving > 0 ? R.string.folder_root : R.string.uncategorized));
        for (FolderStore.Folder folder : tree.folders) {
            if (moving <= 0 || !tree.inside(folder.id, moving)) {
                ids.add(folder.id);
                labels.add(tree.path(folder));
            }
        }
        new AlertDialog.Builder(activity).setTitle(title)
                .setSingleChoiceItems(labels.toArray(new String[0]), ids.indexOf(current), (dialog, item) -> {
                    if (attempt(activity, () -> callback.select(ids.get(item)))) {
                        dialog.dismiss();
                    }
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    static void colors(Activity activity, int current, Selection callback) {
        String[] names = activity.getResources().getStringArray(R.array.folder_color_names);
        ArrayAdapter<String> swatches = new ArrayAdapter<String>(activity,
                android.R.layout.select_dialog_singlechoice, names) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                TextView choice = (TextView) super.getView(position, recycled, parent);
                GradientDrawable sample = FolderSidebar.rounded(color(position), dp(activity, 10));
                sample.setBounds(0, 0, dp(activity, 19), dp(activity, 19));
                choice.setCompoundDrawablePadding(dp(activity, 12));
                choice.setCompoundDrawables(sample, null, null, null);
                return choice;
            }
        };
        new AlertDialog.Builder(activity).setTitle(R.string.folder_color)
                .setSingleChoiceItems(swatches, current, (dialog, item) -> {
                    if (attempt(activity, () -> callback.select(item))) {
                        dialog.dismiss();
                    }
                }).setNegativeButton(R.string.cancel, null).show();
    }

    static boolean attempt(Context context, Runnable action) {
        try {
            action.run();
            return true;
        } catch (SQLiteConstraintException error) {
            feedback(context, R.string.folder_duplicate);
        } catch (IllegalArgumentException error) {
            feedback(context, R.string.folder_missing);
        } catch (SQLException error) {
            feedback(context, R.string.save_failed);
        }
        return false;
    }

    static void feedback(Context context, int message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }
}
