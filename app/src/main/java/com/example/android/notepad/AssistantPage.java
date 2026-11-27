package com.example.android.notepad;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class AssistantPage implements AssistantVoice.Listener {
    private final Activity activity;
    private final AssistantEngine engine;
    private final WorkspacePrefs prefs;
    private final WorkspaceViews views;
    private final LinearLayout root;
    private final NoteAvatar avatar;
    private final TextView mode;
    private final TextView status;
    private int statusLabel;
    private final LinearLayout messages;
    private final ScrollView thread;
    private final LinearLayout prompts;
    private final Button promptToggle;
    private final ScrollView promptCards;
    private final Button cancelDictation;
    private final LinearLayout controls;
    private final EditText question;
    private final ImageButton send;
    private final ImageButton microphone;
    private final AssistantVoice voice;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private boolean alive = true;
    private boolean active;
    private boolean working;
    private boolean dictating;
    private AssistantEngine.Change pendingNote;
    private String lastReply = "";

    AssistantPage(Activity activity, AssistantEngine engine, WorkspacePrefs prefs) {
        this.activity = activity;
        this.engine = engine;
        this.prefs = prefs;
        views = new WorkspaceViews(activity);
        root = views.column();
        mode = views.text("", 13, R.color.muted_ink, false);
        LinearLayout header = views.heading(R.string.tab_assistant, mode, NoteIcons.Icon.MIC);
        header.addView(views.button(R.string.avatar_change, ignored ->
                activity.startActivity(new Intent(activity, AvatarGalleryActivity.class))));
        root.addView(header);

        FrameLayout stage = new FrameLayout(activity);
        stage.setBackgroundResource(R.drawable.assistant_stage);
        LinearLayout.LayoutParams stageParams = new LinearLayout.LayoutParams(-1, views.dp(170));
        stageParams.setMargins(views.dp(20), 0, views.dp(20), 0);
        root.addView(stage, stageParams);
        avatar = new NoteAvatar(activity, false);
        stage.addView(avatar, new FrameLayout.LayoutParams(-1, -1));
        status = views.text(activity.getString(R.string.voice_ready), 12, R.color.accent, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(views.dp(12), views.dp(5), views.dp(12), views.dp(5));
        status.setBackgroundDrawable(FolderSidebar.rounded(0xEFFFFFFF, views.dp(16)));
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        statusParams.bottomMargin = views.dp(7);
        stage.addView(status, statusParams);
        status.setVisibility(View.GONE);

        messages = views.column();
        messages.setPadding(views.dp(20), views.dp(8), views.dp(20), views.dp(6));
        thread = views.scroll(messages);
        root.addView(thread, new LinearLayout.LayoutParams(-1, 0, 1f));
        bubble(activity.getString(R.string.assistant_welcome), false);

        prompts = views.column();
        promptToggle = views.button(R.string.assistant_tips_collapse,
                view -> showPromptCards(!promptCardsVisible()));
        prompts.addView(promptToggle, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout guide = views.column();
        guide.setPadding(0, views.dp(5), 0, 0);
        promptCards = views.scroll(guide);
        int guideHeight = Math.min(views.dp(185), activity.getResources().getDisplayMetrics().heightPixels / 4);
        prompts.addView(promptCards, new LinearLayout.LayoutParams(-1, guideHeight));

        LinearLayout overview = promptRow(guide);
        views.promptCard(overview, NoteIcons.Icon.TASK, activity.getString(R.string.ask_tasks), 52,
                () -> submit(activity.getString(R.string.ask_tasks), false));
        views.promptCard(overview, NoteIcons.Icon.DOCUMENT, activity.getString(R.string.ask_notes), 52,
                () -> submit(activity.getString(R.string.ask_notes), false));

        LinearLayout lookup = promptRow(guide);
        addExample(lookup, NoteIcons.Icon.SEARCH, R.string.assistant_tip_find, R.string.assistant_example_find);
        views.promptCard(lookup, NoteIcons.Icon.MIC, activity.getString(R.string.quick_note), 52, this::startQuickNote);

        LinearLayout actions = promptRow(guide);
        addExample(actions, NoteIcons.Icon.PENCIL, R.string.assistant_tip_create_note, R.string.assistant_example_create_note);
        addExample(actions, NoteIcons.Icon.CHECKBOX, R.string.assistant_tip_create_task, R.string.assistant_example_create_task);
        addExample(actions, NoteIcons.Icon.PIN, R.string.assistant_tip_pin, R.string.assistant_example_pin);

        LinearLayout.LayoutParams promptsParams = new LinearLayout.LayoutParams(-1, -2);
        promptsParams.setMargins(views.dp(20), 0, views.dp(20), views.dp(1));
        root.addView(prompts, promptsParams);
        cancelDictation = views.button(R.string.quick_note_cancel, view -> cancelQuickNote());
        cancelDictation.setVisibility(View.GONE);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(-1, -2);
        cancelParams.setMargins(views.dp(20), 0, views.dp(20), views.dp(1));
        root.addView(cancelDictation, cancelParams);
        controls = views.row();
        controls.setVisibility(View.GONE);
        LinearLayout.LayoutParams controlParams = new LinearLayout.LayoutParams(-1, -2);
        controlParams.setMargins(views.dp(20), 0, views.dp(20), views.dp(3));
        root.addView(controls, controlParams);

        LinearLayout composer = views.row();
        composer.setPadding(views.dp(20), views.dp(3), views.dp(20), views.dp(8));
        microphone = views.icon(NoteIcons.Icon.MIC, R.string.voice_start, view -> {
            if (!working) {
                showPromptCards(false);
                voiceToggle();
            }
        });
        composer.addView(microphone, new LinearLayout.LayoutParams(views.dp(48), views.dp(48)));
        question = new EditText(activity);
        question.setId(R.id.assistant_input);
        question.setTextColor(views.color(R.color.ink));
        question.setHintTextColor(views.color(R.color.faint_ink));
        question.setTextSize(15);
        question.setHint(R.string.assistant_hint);
        question.setSingleLine(true);
        question.setImeOptions(EditorInfo.IME_ACTION_SEND);
        question.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});
        question.setOnFocusChangeListener((view, focused) -> {
            if (focused) showPromptCards(false);
        });
        question.setBackgroundResource(R.drawable.note_search_field);
        question.setPadding(views.dp(9), 0, views.dp(9), 0);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(0, views.dp(48), 1f);
        inputParams.setMargins(views.dp(7), 0, views.dp(7), 0);
        composer.addView(question, inputParams);
        send = views.icon(NoteIcons.Icon.SEND, R.string.assistant_send,
                view -> submit(question.getText().toString(), false));
        send.setId(R.id.assistant_send);
        composer.addView(send, new LinearLayout.LayoutParams(views.dp(48), views.dp(48)));
        question.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEND) return false;
            submit(question.getText().toString(), false);
            return true;
        });
        root.addView(composer);
        voice = new AssistantVoice(activity, prefs, this);
    }

    View root() { return root; }

    void active(boolean value) {
        active = value;
        if (value) {
            avatar.setModel(prefs.avatar());
            avatar.setActive(true);
            mode.setText(prefs.token().isEmpty() ? R.string.assistant_local : R.string.assistant_online);
            voiceState(R.string.voice_ready);
        } else {
            avatar.setActive(false);
        }
        voice.visible(value);
    }

    boolean dictating() { return dictating; }

    void dictating(boolean enabled) {
        dictating = enabled;
        question.setHint(enabled ? R.string.quick_note_hint : R.string.assistant_hint);
        cancelDictation.setVisibility(enabled ? View.VISIBLE : View.GONE);
        prompts.setVisibility(enabled ? View.GONE : View.VISIBLE);
    }

    void startQuickNote() {
        if (!active || working || voice.busy()) return;
        dictating(true);
        clearControls();
        bubble(activity.getString(R.string.quick_note_prompt), false);
        voiceToggle();
    }

    private void cancelQuickNote() {
        voice.visible(false);
        voice.visible(active);
        dictating(false);
        voiceState(R.string.voice_ready);
    }

    private LinearLayout promptRow(LinearLayout guide) {
        LinearLayout row = views.row();
        guide.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private boolean promptCardsVisible() {
        return promptCards.getVisibility() == View.VISIBLE;
    }

    private void showPromptCards(boolean visible) {
        promptCards.setVisibility(visible ? View.VISIBLE : View.GONE);
        promptToggle.setText(visible ? R.string.assistant_tips_collapse : R.string.assistant_tips_expand);
        if (visible) {
            InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(question.getWindowToken(), 0);
            question.clearFocus();
        }
    }

    private void addExample(LinearLayout row, NoteIcons.Icon icon, int label, int example) {
        views.promptCard(row, icon, activity.getString(label), 52, () -> {
            if (working || voice.busy()) return;
            question.setText(example);
            question.setSelection(question.length());
            showPromptCards(false);
        });
    }

    private void submit(String query, boolean spoken) {
        String words = query.trim();
        if (words.isEmpty() || working || voice.busy()) return;
        boolean recordingNote = dictating;
        dictating(false);
        showPromptCards(false);
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Activity.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(question.getWindowToken(), 0);
        question.setText("");
        question.clearFocus();
        clearControls();
        bubble(words, true);
        setWorking(true);
        work.execute(() -> {
            AssistantEngine.Reply reply;
            try {
                if (recordingNote) {
                    reply = engine.dictate(words);
                } else {
                    String token = prefs.token();
                    AssistantEngine.Analysis cloud = token.isEmpty() ? null : new DashScopeAssistant(prefs.host(), token);
                    reply = engine.answer(words, cloud);
                }
            } catch (RuntimeException error) {
                reply = new AssistantEngine.Reply(activity.getString(R.string.save_failed));
            }
            AssistantEngine.Reply resolved = reply;
            activity.runOnUiThread(() -> {
                if (alive) render(resolved, spoken, recordingNote);
            });
        });
    }

    private void render(AssistantEngine.Reply reply, boolean spoken, boolean recordingNote) {
        setWorking(false);
        pendingNote = recordingNote ? reply.change : null;
        lastReply = pendingNote == null ? reply.text : reply.text + "\n\n"
                + activity.getString(R.string.quick_note_confirm);
        bubble(lastReply, false);
        if (reply.change != null) {
            int confirm = recordingNote ? R.string.assistant_save_note : R.string.assistant_confirm;
            controls.addView(views.button(confirm, view -> apply(reply.change, spoken)));
            controls.addView(views.button(R.string.cancel, view -> cancelProposal()));
        }
        if (reply.open != null) {
            controls.addView(views.button(R.string.open_note, view -> open(reply.open)));
        }
        controls.addView(views.button(R.string.voice_read, view -> voice.speak(lastReply)));
        controls.setVisibility(View.VISIBLE);
        if (active && spoken && prefs.autoSpeak()) voice.speak(lastReply);
    }

    private void cancelProposal() {
        clearControls();
        bubble(activity.getString(R.string.assistant_canceled), false);
    }

    private void apply(AssistantEngine.Change change, boolean spoken) {
        clearControls();
        setWorking(true);
        work.execute(() -> {
            String feedback;
            try {
                feedback = change.execute();
            } catch (RuntimeException error) {
                feedback = activity.getString(R.string.save_failed);
            }
            String message = feedback;
            activity.runOnUiThread(() -> {
                if (alive) render(new AssistantEngine.Reply(message), spoken, false);
            });
        });
    }

    private void open(Uri uri) {
        activity.startActivity(new Intent(Intent.ACTION_EDIT, uri, activity, NoteEditor.class));
    }

    private void clearControls() {
        pendingNote = null;
        controls.removeAllViews();
        controls.setVisibility(View.GONE);
    }

    private void bubble(String content, boolean user) {
        TextView text = views.text(content, 15, R.color.ink, false);
        text.setLineSpacing(views.dp(3), 1);
        text.setPadding(views.dp(12), views.dp(9), views.dp(12), views.dp(9));
        text.setBackgroundDrawable(FolderSidebar.rounded(user ? views.color(R.color.accent_soft)
                : views.color(R.color.surface), views.dp(15)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = user ? Gravity.RIGHT : Gravity.LEFT;
        params.topMargin = views.dp(6);
        params.leftMargin = views.dp(user ? 32 : 0);
        params.rightMargin = views.dp(user ? 0 : 32);
        messages.addView(text, params);
        while (messages.getChildCount() > 30) messages.removeViewAt(0);
        thread.post(() -> thread.fullScroll(View.FOCUS_DOWN));
    }

    private void setWorking(boolean value) {
        working = value;
        send.setEnabled(!value);
        microphone.setEnabled(!value);
        voiceState(value ? R.string.assistant_working : R.string.voice_ready);
    }

    private void voiceToggle() {
        int prompt = R.string.voice_prompt;
        if (dictating) prompt = R.string.quick_note_prompt;
        else if (pendingNote != null) prompt = R.string.quick_note_confirm;
        voice.toggle(prompt);
    }

    void recognition(int result, Intent data) {
        voice.recognized(result, data);
    }

    void permission(boolean available) {
        voice.permissionResult(available);
    }

    @Override
    public void voiceState(int label) {
        boolean recording = label == R.string.voice_recording;
        if (recording != (statusLabel == R.string.voice_recording)) {
            NoteIcons.show(microphone, recording ? NoteIcons.Icon.STOP : NoteIcons.Icon.MIC, views.color(R.color.accent));
        }
        statusLabel = label;
        status.setText(label);
        status.setVisibility(label == R.string.voice_ready ? View.GONE : View.VISIBLE);
        microphone.setContentDescription(activity.getString(recording ? R.string.voice_stop : R.string.voice_start));
        boolean recognizing = label == R.string.voice_transcribing;
        microphone.setEnabled(!working && !recognizing);
        send.setEnabled(!working && !recording && !recognizing);
        microphone.setAlpha(microphone.isEnabled() ? 1f : 0.45f);
        send.setAlpha(send.isEnabled() ? 1f : 0.45f);
    }

    @Override
    public void transcription(String words) {
        if (!active) return;
        if (pendingNote != null) {
            String command = words.replaceAll("[\\s。！!，,？?]", "");
            if (command.matches("(?:请|帮我|请帮我)?(?:确认保存|保存笔记|保存|存下来|存一下)")) {
                apply(pendingNote, true);
                return;
            }
            if (command.matches("(?:请|帮我|请帮我)?(?:取消保存|取消|不保存)")) {
                cancelProposal();
                if (prefs.autoSpeak()) voice.speak(activity.getString(R.string.assistant_canceled));
                return;
            }
            dictating(true);
        }
        submit(words, true);
    }

    @Override
    public void speaking(boolean value) {
        avatar.setSpeaking(value);
        if (value) voiceState(R.string.voice_speaking);
        else if (!working && statusLabel == R.string.voice_speaking) {
            voiceState(R.string.voice_ready);
        }
    }

    void destroy() {
        alive = false;
        voice.destroy();
        avatar.release();
        work.shutdownNow();
    }
}
