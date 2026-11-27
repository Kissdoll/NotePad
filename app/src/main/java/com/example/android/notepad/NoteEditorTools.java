package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputFilter;
import android.text.Layout;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import static com.example.android.notepad.NoteFormatting.Kind;
import static com.example.android.notepad.NoteIcons.Icon;

final class NoteEditorTools {
    private enum Panel { WRITING, FORMAT, FONT, PARAGRAPH }

    private final Activity activity;
    private final NoteBodyEditor editor;
    private final ScrollView container;
    private final LinearLayout options;
    private final LinearLayout toolbar;
    private final ImageButton[] toolButtons = new ImageButton[4];
    private final boolean locked;
    private final int ink;
    private final int accent;
    private final int tile;
    private Panel active;
    private int formatTab;
    private int writingRequest;

    NoteEditorTools(Activity activity, NoteBodyEditor editor, boolean locked, Runnable chooseImage) {
        this.activity = activity;
        this.editor = editor;
        this.locked = locked;
        container = (ScrollView) activity.findViewById(R.id.editor_tools);
        options = (LinearLayout) activity.findViewById(R.id.editor_tool_options);
        ink = color(R.color.ink);
        accent = color(R.color.accent);
        tile = color(R.color.paper);
        toolbar = (LinearLayout) activity.findViewById(R.id.editor_toolbar);
        Icon[] icons = {Icon.WRITING, Icon.FORMAT, Icon.FONT, Icon.ALIGN_LEFT, Icon.CHECKBOX, Icon.PHOTO};
        String[] labels = {"AI 写作", "正文格式", "字体、字号和颜色", "段落格式", "当前行勾选框", "插入图片"};
        for (int i = 0; i < icons.length; i++) {
            ImageButton button = iconButton(activity, icons[i], labels[i], ink);
            toolbar.addView(button, new LinearLayout.LayoutParams(0, dp(48), 1));
            if (i < toolButtons.length) {
                toolButtons[i] = button;
                Panel panel = Panel.values()[i];
                button.setOnClickListener(view -> open(panel));
            } else if (i == 4) {
                button.setOnClickListener(view -> {
                    close();
                    editor.checkbox();
                });
            } else {
                button.setOnClickListener(view -> {
                    close();
                    chooseImage.run();
                });
            }
        }
    }

    static ImageButton iconButton(Context context, Icon icon, String label, int color) {
        ImageButton button = new ImageButton(context, null, android.R.attr.borderlessButtonStyle);
        button.setContentDescription(label);
        NoteIcons.show(button, icon, color);
        return button;
    }

    boolean close() {
        if (active == null) return false;
        if (active == Panel.WRITING) {
            InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(container.getWindowToken(), 0);
        }
        active = null;
        writingRequest++;
        container.setVisibility(View.GONE);
        toolbar.setVisibility(View.VISIBLE);
        options.removeAllViews();
        updateIcons();
        return true;
    }

    private void open(Panel panel) {
        if (active == panel) {
            close();
            return;
        }
        if (panel == Panel.WRITING && locked) {
            toast("加锁笔记仅支持本地编辑");
            return;
        }
        close();
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(editor.input.getWindowToken(), 0);
        active = panel;
        toolbar.setVisibility(panel == Panel.WRITING ? View.GONE : View.VISIBLE);
        container.setVisibility(View.VISIBLE);
        updateIcons();
        switch (panel) {
            case WRITING: showWriting(); break;
            case FORMAT: showFormats(); break;
            case FONT: showFont(); break;
            case PARAGRAPH: showParagraph(); break;
        }
        limitHeight();
    }

    private void updateIcons() {
        Icon[] icons = {Icon.WRITING, Icon.FORMAT, Icon.FONT, Icon.ALIGN_LEFT};
        for (int i = 0; i < toolButtons.length; i++) {
            toolButtons[i].setSelected(active == Panel.values()[i]);
            NoteIcons.show(toolButtons[i], icons[i], active == Panel.values()[i] ? accent : ink);
        }
    }

    private void limitHeight() {
        int width = activity.getResources().getDisplayMetrics().widthPixels;
        int screen = activity.getResources().getDisplayMetrics().heightPixels;
        options.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int heightLimit = screen * (active == Panel.WRITING ? 47 : 44) / 100;
        container.getLayoutParams().height = Math.min(options.getMeasuredHeight(), heightLimit);
        container.requestLayout();
        container.scrollTo(0, 0);
    }

    private void showFormats() {
        options.removeAllViews();
        LinearLayout tabs = row();
        String[] names = {"文字样式", "符号", "分割线", "图文模板"};
        for (int i = 0; i < names.length; i++) {
            final int tab = i;
            choice(tabs, names[i], () -> {
                formatTab = tab;
                showFormats();
                limitHeight();
            }, i == formatTab);
        }
        switch (formatTab) {
            case 0:
                LinearLayout styles = row();
                choice(styles, "「强调」", () -> editor.styled("「", "」", Kind.BOLD, 1), false);
                choice(styles, "“引用”", () -> editor.styled("“", "”", Kind.ITALIC, 1), false);
                choice(styles, "下划线", () -> editor.apply(Kind.UNDERLINE, 1, true), false);
                choice(row(), "高亮文字", () -> editor.apply(Kind.HIGHLIGHT, 0xFFF8E5A4, true), false);
                break;
            case 1:
                LinearLayout symbols = row();
                for (String symbol : new String[]{"★", "◆", "►", "✓", "✦", "※", "→", "✿"}) {
                    choice(symbols, symbol, () -> editor.insert(symbol), false);
                }
                break;
            case 2:
                for (String divider : new String[]{"─────────────", "· · · · · · · · · · · ·", "━━━ ◆ ━━━"}) {
                    choice(row(), divider, () -> editor.insertDivider(divider), false);
                }
                break;
            case 3:
                LinearLayout templates = row();
                choice(templates, "图文日记", () -> template("图文日记", "今天发生了什么\n\n我的感受"), false);
                choice(templates, "读书卡片", () -> template("读书卡片", "书名\n\n摘录\n\n阅读心得"), false);
                choice(templates, "活动记录", () -> template("活动记录", "时间与地点\n\n活动内容\n\n后续安排"), false);
                break;
            default: throw new AssertionError(formatTab);
        }
    }

    private void template(String heading, String sections) {
        editor.insertTemplate(heading, sections);
        close();
    }

    private void showFont() {
        LinearLayout styles = row();
        style(styles, "B", "粗体", Kind.BOLD, 1, Typeface.BOLD);
        style(styles, "I", "斜体", Kind.ITALIC, 1, Typeface.ITALIC);
        style(styles, "U", "下划线", Kind.UNDERLINE, 1, Typeface.NORMAL)
                .setPaintFlags(android.graphics.Paint.UNDERLINE_TEXT_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);
        style(styles, "S", "删除线", Kind.STRIKE, 1, Typeface.NORMAL)
                .setPaintFlags(android.graphics.Paint.STRIKE_THRU_TEXT_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);
        style(styles, "高亮", "高亮", Kind.HIGHLIGHT, 0xFFF8E5A4, Typeface.NORMAL);

        caption("字体");
        LinearLayout families = row();
        fontChoice(families, "无衬线", Kind.FONT, "sans-serif");
        fontChoice(families, "衬线", Kind.FONT, "serif");
        fontChoice(families, "等宽", Kind.FONT, "monospace");

        caption("字号");
        LinearLayout sizes = scrollRow();
        for (int size : new int[]{10, 12, 14, 16, 18, 20, 24, 30, 36}) {
            fontChoice(sizes, Integer.toString(size), Kind.SIZE, size).setLayoutParams(
                    new LinearLayout.LayoutParams(dp(42), dp(44)));
        }

        caption("字体颜色");
        LinearLayout palette = row();
        int[] colors = {ink, 0xFF677B74, 0xFFBD2635, 0xFFA84B13, 0xFF806000, accent, 0xFF265BB3, 0xFF764E9C};
        String[] names = {"墨色", "灰色", "红色", "橙色", "金色", "绿色", "蓝色", "紫色"};
        for (int i = 0; i < colors.length; i++) {
            int selected = colors[i];
            TextView swatch = choice(palette, isActive(Kind.COLOR, selected) ? "✓" : "", () -> {
                editor.apply(Kind.COLOR, selected, false);
                refreshFont();
            }, false);
            swatch.setTextColor(Color.WHITE);
            swatch.setBackgroundDrawable(solid(selected, 8));
            swatch.setContentDescription(names[i]);
        }
    }

    private TextView style(LinearLayout row, String text, String name, Kind kind, Object value, int style) {
        TextView choice = choice(row, text, () -> {
            editor.apply(kind, value, true);
            refreshFont();
        }, isActive(kind, value));
        choice.setTypeface(Typeface.DEFAULT, style);
        choice.setContentDescription(name);
        return choice;
    }

    private TextView fontChoice(LinearLayout row, String label, Kind kind, Object value) {
        return choice(row, label, () -> {
            editor.apply(kind, value, false);
            refreshFont();
        }, isActive(kind, value));
    }

    private boolean isActive(Kind kind, Object expected) {
        Object value = NoteFormatting.valueAt(editor.input.getText(), editor.start(), editor.end(), kind);
        if (value == null && kind == Kind.SIZE) value = new WorkspacePrefs(activity).fontSize();
        if (value == null && kind == Kind.COLOR) value = ink;
        if (value == null && kind == Kind.FONT) value = "sans-serif";
        return expected.equals(value);
    }

    private void refreshFont() {
        options.removeAllViews();
        showFont();
    }

    private void showParagraph() {
        options.removeAllViews();
        LinearLayout alignments = row();
        Icon[] icons = {Icon.ALIGN_LEFT, Icon.ALIGN_CENTER, Icon.ALIGN_RIGHT};
        Layout.Alignment[] values = {Layout.Alignment.ALIGN_NORMAL, Layout.Alignment.ALIGN_CENTER,
                Layout.Alignment.ALIGN_OPPOSITE};
        String[] labels = {"左对齐", "居中对齐", "右对齐"};
        int start = NoteFormatting.lineStart(editor.input.getText(), editor.start());
        Object alignment = NoteFormatting.valueAt(editor.input.getText(), start, start, Kind.ALIGN);
        for (int i = 0; i < icons.length; i++) {
            Layout.Alignment value = values[i];
            boolean selected = value.name().equals(alignment)
                    || (alignment == null && value == Layout.Alignment.ALIGN_NORMAL);
            ImageButton button = iconButton(activity, icons[i], labels[i], selected ? accent : ink);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(48), 1);
            size.setMargins(dp(2), 0, dp(2), 0);
            alignments.addView(button, size);
            button.setBackgroundDrawable(solid(selected ? color(R.color.accent_soft) : tile, 8));
            button.setOnClickListener(view -> {
                editor.align(value);
                showParagraph();
            });
        }
        LinearLayout numbering = row();
        choice(numbering, "•  圆点编号", () -> editor.list(0), false);
        choice(numbering, "1.  数字编号", () -> editor.list(1), false);
        choice(numbering, "a.  字母编号", () -> editor.list(2), false);
    }

    private void showWriting() {
        WorkspaceViews views = new WorkspaceViews(activity);
        LinearLayout header = views.row();
        header.setPadding(dp(6), 0, 0, 0);
        TextView heading = views.text("AI 写作", 22, R.color.ink, true);
        header.addView(heading);
        boolean configured = !new WorkspacePrefs(activity).token().isEmpty();
        TextView status = views.text(configured ? "已配置百炼" : "待配置百炼", 11, R.color.accent, true);
        status.setPadding(dp(8), dp(3), dp(8), dp(3));
        status.setBackgroundDrawable(solid(color(R.color.accent_soft), 12));
        LinearLayout.LayoutParams badge = new LinearLayout.LayoutParams(-2, -2);
        badge.leftMargin = dp(9);
        header.addView(status, badge);
        header.addView(new View(activity), new LinearLayout.LayoutParams(0, 1, 1f));
        ImageButton dismiss = iconButton(activity, Icon.CLOSE, "关闭 AI 写作", ink);
        dismiss.setOnClickListener(view -> close());
        header.addView(dismiss, new LinearLayout.LayoutParams(dp(48), dp(48)));
        options.addView(header);

        LinearLayout entry = views.row();
        entry.setBackgroundDrawable(solid(tile, 24));
        entry.setPadding(dp(12), 0, dp(4), 0);
        LinearLayout.LayoutParams entryParams = new LinearLayout.LayoutParams(-1, -2);
        entryParams.setMargins(dp(4), dp(5), dp(4), 0);
        options.addView(entry, entryParams);
        ImageView writingIcon = new ImageView(activity);
        NoteIcons.show(writingIcon, Icon.WRITING, accent);
        entry.addView(writingIcon, new LinearLayout.LayoutParams(dp(25), dp(25)));
        EditText prompt = new EditText(activity);
        prompt.setTextSize(14);
        prompt.setHint("输入创作要求");
        prompt.setTextColor(ink);
        prompt.setHintTextColor(color(R.color.faint_ink));
        prompt.setBackgroundDrawable(null);
        prompt.setPadding(dp(9), 0, 0, 0);
        prompt.setGravity(Gravity.CENTER_VERTICAL);
        prompt.setSingleLine(true);
        prompt.setImeOptions(EditorInfo.IME_ACTION_SEND);
        prompt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1500)});
        entry.addView(prompt, new LinearLayout.LayoutParams(0, dp(48), 1f));
        ImageButton send = iconButton(activity, Icon.SEND, "发送创作要求", accent);
        entry.addView(send, new LinearLayout.LayoutParams(dp(48), dp(48)));
        Runnable submit = () -> {
            String request = prompt.getText().toString().trim();
            if (request.isEmpty()) toast("请输入创作要求");
            else requestWriting(request, false, false);
        };
        send.setOnClickListener(view -> submit.run());
        prompt.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEND) return false;
            submit.run();
            return true;
        });
        TextView disclosure = caption("生成时将把当前选区或正文发送到百炼。");
        disclosure.setPadding(dp(6), dp(6), dp(6), dp(9));

        LinearLayout editing = writingRow(views);
        writingPreset(views, editing, Icon.DOCUMENT, "总结", "总结要点，保留关键事实和结论");
        writingPreset(views, editing, Icon.SPARKLE, "润色", "润色语言和表达，保留原意");
        LinearLayout length = writingRow(views);
        writingPreset(views, length, Icon.SHRINK_TEXT, "缩写", "缩短原文，保留核心信息");
        writingPreset(views, length, Icon.EXPAND_TEXT, "扩写", "在不编造事实的前提下扩写原文");
        LinearLayout finishing = writingRow(views);
        writingPreset(views, finishing, Icon.PENCIL, "续写", "接着原文续写，只提供新增段落");
        writingPreset(views, finishing, Icon.SPELLCHECK, "修正语法", "修正语法、错别字和标点，保留原意");
        writingPreset(views, finishing, Icon.FORMAT, "智能排版", "按主题重排段落，视需要加入小标题和列表");
    }

    private LinearLayout writingRow(WorkspaceViews views) {
        LinearLayout line = views.row();
        options.addView(line, new LinearLayout.LayoutParams(-1, -2));
        return line;
    }

    private void writingPreset(WorkspaceViews views, LinearLayout row, Icon icon, String label, String requirement) {
        views.promptCard(row, icon, label, 58, () -> requestWriting(requirement, true, "续写".equals(label)));
    }

    private void requestWriting(String requirement, boolean needsText, boolean continuation) {
        WorkspacePrefs prefs = new WorkspacePrefs(activity);
        String token = prefs.token();
        if (token.isEmpty()) {
            toast("请先在设置中配置百炼 API Key");
            return;
        }
        int from = editor.start();
        int to = editor.end();
        String original = editor.input.getText().toString();
        String source = (from == to ? original : original.substring(from, to)).trim();
        if (needsText && source.isEmpty()) {
            toast("请先输入正文或选择文字");
            return;
        }
        if (source.length() > 16000) {
            toast("请选取 16000 字符以内的正文再生成");
            return;
        }
        close();
        int request = ++writingRequest;
        AlertDialog waiting = new AlertDialog.Builder(activity).setMessage("正在生成…")
                .setNegativeButton("取消", (dialog, which) -> writingRequest++).create();
        waiting.setOnCancelListener(dialog -> writingRequest++);
        waiting.show();
        new Thread(() -> {
            String result = null;
            try {
                result = new DashScopeAssistant(prefs.host(), token).writeNote(requirement, source);
            } catch (Exception ignored) {
                // Feedback omits network details and credentials.
            }
            String draft = result;
            activity.runOnUiThread(() -> {
                if (request != writingRequest || activity.isFinishing()
                        || (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) return;
                waiting.dismiss();
                if (draft == null) {
                    toast("生成失败，请检查网络和百炼配置后重试");
                    return;
                }
                AlertDialog.Builder preview = new AlertDialog.Builder(activity).setTitle("AI 写作预览")
                        .setMessage(draft).setNegativeButton("取消", null)
                        .setPositiveButton("插入", (dialog, which) -> {
                            String current = editor.input.getText().toString();
                            int at = editor.end();
                            if (original.equals(current)) at = continuation && from == to ? current.length() : to;
                            String before = at > 0 && current.charAt(at - 1) != '\n' ? "\n\n" : "";
                            String after = at < current.length() && current.charAt(at) != '\n' ? "\n\n" : "";
                            editor.replace(at, at, before + draft + after);
                        });
                if (!continuation && !source.isEmpty() && original.equals(editor.input.getText().toString())) {
                    boolean selection = from != to;
                    preview.setNeutralButton(selection ? "替换选区" : "替换正文",
                            (dialog, which) -> editor.replace(selection ? from : 0, selection ? to : original.length(), draft));
                }
                preview.show();
            });
        }, "note-writing").start();
    }

    private TextView caption(String text) {
        TextView label = new TextView(activity);
        label.setText(text);
        label.setTextSize(12);
        label.setTextColor(color(R.color.muted_ink));
        label.setPadding(dp(4), dp(4), dp(4), dp(2));
        options.addView(label);
        return label;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(5));
        options.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private LinearLayout scrollRow() {
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        options.addView(scroll);
        LinearLayout row = new LinearLayout(activity);
        scroll.addView(row);
        return row;
    }

    private TextView choice(LinearLayout row, String text, Runnable onClick, boolean selected) {
        TextView button = new TextView(activity);
        button.setText(text);
        button.setTextSize(13);
        button.setTextColor(selected ? accent : ink);
        button.setGravity(android.view.Gravity.CENTER);
        button.setFocusable(true);
        button.setSelected(selected);
        button.setBackgroundDrawable(solid(selected ? color(R.color.accent_soft) : tile, 8));
        button.setOnClickListener(view -> onClick.run());
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(44), 1);
        size.setMargins(dp(2), 0, dp(2), 0);
        row.addView(button, size);
        return button;
    }

    private GradientDrawable solid(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int size) {
        return FolderDialogs.dp(activity, size);
    }

    private int color(int id) {
        return activity.getResources().getColor(id);
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }
}
