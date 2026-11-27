package com.example.android.notepad;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class WorkspaceViews {
    private final Context context;

    WorkspaceViews(Context context) {
        this.context = context;
    }

    int dp(int size) {
        return FolderDialogs.dp(context, size);
    }

    int color(int id) {
        return context.getResources().getColor(id);
    }

    LinearLayout column() {
        LinearLayout result = new LinearLayout(context);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    LinearLayout row() {
        LinearLayout result = new LinearLayout(context);
        result.setGravity(Gravity.CENTER_VERTICAL);
        return result;
    }

    TextView text(CharSequence value, int size, int color, boolean bold) {
        TextView result = new TextView(context);
        result.setText(value);
        result.setTextSize(size);
        result.setTextColor(color(color));
        if (bold) {
            result.setTypeface(null, Typeface.BOLD);
        }
        return result;
    }

    Button button(int label, View.OnClickListener listener) {
        Button result = new Button(context);
        result.setText(label);
        result.setTextColor(color(R.color.accent));
        result.setTextSize(13);
        if (Build.VERSION.SDK_INT >= 14) result.setAllCaps(false);
        if (Build.VERSION.SDK_INT >= 21) result.setStateListAnimator(null);
        result.setMinWidth(dp(52));
        result.setMinimumWidth(dp(52));
        result.setMinHeight(dp(46));
        result.setPadding(dp(12), 0, dp(12), 0);
        result.setBackgroundResource(R.drawable.note_button_soft);
        result.setOnClickListener(listener);
        return result;
    }

    ImageButton icon(int asset, int description, View.OnClickListener listener) {
        ImageButton button = iconButton(description, listener);
        button.setImageResource(asset);
        return button;
    }

    ImageButton icon(NoteIcons.Icon symbol, int description, View.OnClickListener listener) {
        ImageButton button = iconButton(description, listener);
        NoteIcons.show(button, symbol, color(R.color.accent));
        return button;
    }

    private ImageButton iconButton(int description, View.OnClickListener listener) {
        ImageButton button = new ImageButton(context);
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        button.setPadding(dp(11), dp(11), dp(11), dp(11));
        button.setBackgroundResource(R.drawable.note_button_soft);
        button.setContentDescription(context.getString(description));
        button.setOnClickListener(listener);
        return button;
    }

    void promptCard(LinearLayout row, NoteIcons.Icon symbol, String label, int height, Runnable run) {
        LinearLayout card = column();
        card.setGravity(Gravity.CENTER);
        card.setMinimumHeight(dp(height));
        card.setPadding(dp(3), dp(5), dp(3), dp(5));
        card.setBackgroundResource(R.drawable.note_button_soft);
        card.setFocusable(true);
        card.setContentDescription(label);
        card.setOnClickListener(view -> run.run());

        ImageView icon = new ImageView(context);
        NoteIcons.show(icon, symbol, color(R.color.accent));
        card.addView(icon, new LinearLayout.LayoutParams(dp(23), dp(23)));
        TextView caption = text(label, 13, R.color.ink, true);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-1, -2);
        captionParams.topMargin = dp(3);
        card.addView(caption, captionParams);
        if (Build.VERSION.SDK_INT >= 16) {
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0, -2, 1f);
        cardParams.setMargins(dp(4), 0, dp(4), dp(7));
        row.addView(card, cardParams);
    }

    void action(LinearLayout row, NoteIcons.Icon symbol, int label, int fill, int tint, boolean enabled,
            View.OnClickListener click) {
        LinearLayout cell = column();
        cell.setGravity(Gravity.CENTER);
        cell.setMinimumHeight(dp(54));
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        icon.setBackgroundDrawable(FolderSidebar.rounded(fill, dp(20)));
        NoteIcons.show(icon, symbol, tint);
        cell.addView(icon, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView caption = text(context.getString(label), 12, R.color.ink, false);
        caption.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-1, -2);
        captionParams.topMargin = dp(4);
        cell.addView(caption, captionParams);
        cell.setContentDescription(context.getString(label));
        cell.setOnClickListener(click);
        cell.setEnabled(enabled);
        cell.setAlpha(enabled ? 1f : 0.44f);
        row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    LinearLayout pageHeader(int title, Runnable back) {
        LinearLayout result = row();
        result.setPadding(dp(16), dp(12), dp(20), dp(10));
        TextView arrow = text("‹", 32, R.color.accent, false);
        arrow.setGravity(Gravity.CENTER);
        arrow.setBackgroundResource(R.drawable.note_button_soft);
        arrow.setContentDescription(context.getString(R.string.icon_back));
        arrow.setOnClickListener(view -> back.run());
        result.addView(arrow, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView heading = text(context.getString(title), 24, R.color.ink, true);
        LinearLayout.LayoutParams fill = new LinearLayout.LayoutParams(0, -2, 1f);
        fill.leftMargin = dp(12);
        result.addView(heading, fill);
        return result;
    }

    void link(LinearLayout group, int title, CharSequence detail, Runnable click) {
        divider(group);
        LinearLayout row = row();
        row.setMinimumHeight(dp(52));
        TextView label = text(context.getString(title), 16, R.color.ink, false);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
        if (detail != null && detail.length() > 0) {
            TextView value = text(detail, 13, R.color.muted_ink, false);
            value.setMaxWidth(dp(125));
            value.setSingleLine(true);
            value.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(value);
        }
        ImageView chevron = new ImageView(context);
        chevron.setScaleType(ImageView.ScaleType.CENTER);
        NoteIcons.show(chevron, NoteIcons.Icon.CHEVRON, color(R.color.muted_ink));
        row.addView(chevron, new LinearLayout.LayoutParams(dp(30), dp(42)));
        row.setOnClickListener(view -> click.run());
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    void divider(LinearLayout group) {
        if (group.getChildCount() == 0) return;
        View divider = new View(context);
        divider.setBackgroundColor(color(R.color.border));
        group.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    LinearLayout heading(int title, TextView detail, NoteIcons.Icon symbol) {
        LinearLayout result = row();
        result.setPadding(dp(20), dp(18), dp(20), dp(12));
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        icon.setBackgroundResource(R.drawable.note_button_soft);
        NoteIcons.show(icon, symbol, color(R.color.accent));
        result.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout lines = column();
        TextView name = text(context.getString(title), 24, R.color.ink, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        lines.addView(name);
        if (detail != null) {
            lines.addView(detail);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        params.leftMargin = dp(10);
        result.addView(lines, params);
        return result;
    }

    void append(LinearLayout parent, View child, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(gap);
        parent.addView(child, params);
    }

    LinearLayout card() {
        LinearLayout result = column();
        result.setBackgroundResource(R.drawable.note_surface);
        result.setPadding(dp(16), dp(14), dp(16), dp(14));
        return result;
    }

    ScrollView scroll(LinearLayout content) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    LinearLayout empty(NoteIcons.Icon symbol, int title) {
        LinearLayout result = column();
        result.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(dp(16), dp(16), dp(16), dp(16));
        icon.setBackgroundDrawable(FolderSidebar.rounded(color(R.color.accent_soft), dp(22)));
        NoteIcons.show(icon, symbol, color(R.color.accent));
        result.addView(icon, new LinearLayout.LayoutParams(dp(65), dp(65)));
        TextView label = text(context.getString(title), 17, R.color.muted_ink, true);
        label.setGravity(Gravity.CENTER);
        append(result, label, 12);
        return result;
    }
}
