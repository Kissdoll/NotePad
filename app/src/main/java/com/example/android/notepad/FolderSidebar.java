package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import static com.example.android.notepad.FolderStore.*;

final class FolderSidebar {
    private final Activity activity;
    private final FolderStore store;
    private final FrameLayout host;
    private final WorkspacePrefs prefs;
    private final View main;
    private final FolderDialogs.Selection onSelected;
    private final Runnable onChange;
    private final FrameLayout overlay;
    private final ScrollView drawer;
    private final LinearLayout content;
    private long selected;

    FolderSidebar(Activity activity, FolderStore store, FrameLayout host, View main,
            FolderDialogs.Selection onSelected, Runnable onChange) {
        this.activity = activity;
        this.store = store;
        this.host = host;
        prefs = new WorkspacePrefs(activity);
        this.main = main;
        this.onSelected = onSelected;
        this.onChange = onChange;
        overlay = new FrameLayout(activity);
        overlay.setVisibility(View.GONE);
        View shade = new View(activity);
        shade.setBackgroundColor(0x580F2720);
        shade.setContentDescription(activity.getString(R.string.close_folders));
        shade.setOnClickListener(view -> close());
        overlay.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        drawer = new ScrollView(activity);
        drawer.setClickable(true);
        drawer.setFillViewport(true);
        drawer.setVerticalScrollBarEnabled(false);
        if (Build.VERSION.SDK_INT >= 21) {
            drawer.setElevation(dp(12));
        }
        overlay.addView(drawer, new FrameLayout.LayoutParams(dp(320), -1, Gravity.LEFT));
        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(20), dp(16), dp(28));
        drawer.addView(content, new ScrollView.LayoutParams(-1, -2));
        host.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    }

    boolean isOpen() {
        return overlay.getVisibility() == View.VISIBLE;
    }

    void open(long folder) {
        selected = folder;
        int width = host.getWidth();
        if (width == 0) {
            width = activity.getResources().getDisplayMetrics().widthPixels;
        }
        drawer.getLayoutParams().width = Math.min(dp(348), Math.round(width * 0.79f));
        refresh();
        overlay.setVisibility(View.VISIBLE);
        drawer.requestLayout();
        if (Build.VERSION.SDK_INT >= 19) {
            main.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        if (Build.VERSION.SDK_INT >= 14) {
            drawer.setTranslationX(-drawer.getLayoutParams().width);
            drawer.animate().translationX(0).setDuration(210).start();
        }
    }

    void close() {
        if (Build.VERSION.SDK_INT >= 14) {
            drawer.animate().cancel();
        }
        overlay.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= 19) {
            main.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        }
    }

    void refresh() {
        drawer.setBackgroundColor(prefs.paperColor());
        content.removeAllViews();
        TextView title = text(activity.getString(R.string.folder_header), 27, R.color.ink);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dp(5), 0, 0, dp(14));
        content.addView(title);
        LinearLayout shortcuts = section();
        boolean hideLocked = prefs.hideLocked();
        row(shortcuts, ALL, activity.getString(R.string.all_notes), store.count(ALL, hideLocked), 0,
                NoteIcons.Icon.NOTES, color(R.color.accent));
        row(shortcuts, ROOT, activity.getString(R.string.uncategorized), store.count(ROOT, hideLocked), 0,
                NoteIcons.Icon.UNFILED, 0xFF3984AD);
        row(shortcuts, LOCKED, activity.getString(R.string.locked_notes), store.count(LOCKED), 0,
                NoteIcons.Icon.LOCK, color(R.color.muted_ink));

        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(5), dp(12), 0, 0);
        TextView label = text(activity.getString(R.string.my_folders), 15, R.color.muted_ink);
        label.setTypeface(null, Typeface.BOLD);
        header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView add = icon(NoteIcons.Icon.FOLDER_ADD, color(R.color.accent));
        add.setContentDescription(activity.getString(R.string.new_folder));
        add.setOnClickListener(view -> create(ROOT, 0));
        header.addView(add, new LinearLayout.LayoutParams(dp(48), dp(48)));
        content.addView(header, new LinearLayout.LayoutParams(-1, -2));

        Tree tree = store.tree(hideLocked);
        if (tree.folders.isEmpty()) {
            LinearLayout empty = new WorkspaceViews(activity).empty(NoteIcons.Icon.FOLDER, R.string.folder_none);
            empty.setMinimumHeight(dp(195));
            content.addView(empty, new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            appendFolders(section(), tree, ROOT, 0);
        }
    }

    private void appendFolders(LinearLayout group, Tree tree, long parent, int depth) {
        for (Folder folder : tree.children(parent)) {
            LinearLayout entry = row(group, folder.id, folder.name, folder.count, depth,
                    NoteIcons.Icon.FOLDER, FolderDialogs.color(folder.color));
            entry.setOnLongClickListener(anchor -> {
                showMenu(anchor, folder);
                return true;
            });
            appendFolders(group, tree, folder.id, depth + 1);
        }
    }

    private LinearLayout section() {
        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackgroundResource(R.drawable.note_surface);
        group.setPadding(dp(4), dp(4), dp(4), dp(4));
        content.addView(group, new LinearLayout.LayoutParams(-1, -2));
        return group;
    }

    private LinearLayout row(LinearLayout group, long id, String name, int count, int depth,
            NoteIcons.Icon symbol, int tint) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(54));
        row.setPadding(dp(8 + Math.min(depth, 4) * 13), dp(4), dp(4), dp(4));
        if (id == selected) {
            row.setBackgroundDrawable(rounded(color(R.color.accent_soft), dp(11)));
        }
        ImageView image = icon(symbol, tint);
        image.setBackgroundDrawable(rounded((tint & 0x00FFFFFF) | 0x19000000, dp(9)));
        row.addView(image, new LinearLayout.LayoutParams(dp(33), dp(33)));
        TextView title = text(name, 16, R.color.ink);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if (id == selected) {
            title.setTypeface(null, Typeface.BOLD);
        }
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1f);
        titleParams.leftMargin = dp(10);
        row.addView(title, titleParams);
        TextView total = text(Integer.toString(count), 13, R.color.muted_ink);
        row.addView(total);
        row.addView(icon(NoteIcons.Icon.CHEVRON, color(R.color.faint_ink)),
                new LinearLayout.LayoutParams(dp(26), dp(26)));
        row.setContentDescription(name + "，" + activity.getString(R.string.folder_notes_count, count));
        row.setOnClickListener(view -> {
            close();
            onSelected.select(id);
        });
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private void showMenu(View anchor, Folder folder) {
        PopupMenu menu = new PopupMenu(activity, anchor);
        int[] options = {R.string.rename_folder, R.string.folder_color, R.string.new_child_folder,
                R.string.move_item, R.string.delete_folder};
        for (int index = 0; index < options.length; index++) {
            menu.getMenu().add(0, index, index, options[index]);
        }
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 0:
                    FolderDialogs.name(activity, R.string.rename_folder, folder.name, name -> {
                        store.rename(folder.id, name);
                        changed();
                    });
                    break;
                case 1:
                    FolderDialogs.colors(activity, folder.color, index -> {
                        store.recolor(folder.id, (int) index);
                        changed();
                    });
                    break;
                case 2:
                    create(folder.id, folder.color);
                    break;
                case 3:
                    FolderDialogs.choose(activity, store, R.string.move_item, folder.parent, folder.id, parent -> {
                        store.move(folder.id, parent);
                        changed();
                    });
                    break;
                case 4:
                    confirmDelete(folder);
                    break;
                default:
                    return false;
            }
            return true;
        });
        menu.show();
    }

    private void create(long parent, int color) {
        FolderDialogs.name(activity, parent == ROOT ? R.string.new_folder : R.string.new_child_folder,
                "", name -> {
                    store.create(parent, name, color);
                    changed();
                });
    }

    private void confirmDelete(Folder folder) {
        new AlertDialog.Builder(activity).setTitle(R.string.delete_folder)
                .setMessage(activity.getString(R.string.delete_folder_confirm, folder.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_folder, (dialog, which) -> FolderDialogs.attempt(activity, () -> {
                    store.delete(folder.id);
                    changed();
                })).show();
    }

    private void changed() {
        onChange.run();
        refresh();
    }

    static GradientDrawable rounded(int fill, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(radius);
        return background;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color(color));
        return view;
    }

    private ImageView icon(NoteIcons.Icon symbol, int tint) {
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER);
        NoteIcons.show(image, symbol, tint);
        return image;
    }

    private int color(int resource) {
        return activity.getResources().getColor(resource);
    }

    private int dp(int value) {
        return FolderDialogs.dp(activity, value);
    }
}
