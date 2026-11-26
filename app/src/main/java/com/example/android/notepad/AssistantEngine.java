package com.example.android.notepad;

import android.content.ContentValues;
import android.net.Uri;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.example.android.notepad.NotePad.Notes.*;

final class AssistantEngine {
    private static final String TITLE = "[《“]?(.+?)[》”]?";
    private static final String PREFIX = "^(?:(?:请|帮我|请帮我|麻烦|我想要|我想)\\s*)*";
    private static final Pattern CREATE = pattern("(?:新建|创建|记一条|写一条|记录一条|帮我记)(?:一条|一篇)?笔记\\s*[:：]?\\s*(.+)");
    private static final Pattern DICTATION_PREFIX = Pattern.compile(
            "^(?:请\\s*)?(?:帮我\\s*)?(?:(?:记录|记|写)(?:一下|下来|一条笔记|一篇笔记|笔记)"
                    + "|(?:新建|创建)(?:一条|一篇)?笔记)[：:，,。\\s]*");
    private static final Pattern DICTATION_TITLE = Pattern.compile(
            "^标题(?:是|为)?[：:，,\\s]*(.+?)[。；;，,\\s]*正文(?:是|为)?[：:，,\\s]*(.+)$", Pattern.DOTALL);
    private static final Pattern RENAME = pattern("(?:重命名|把|将)\\s*(?:笔记)?\\s*" + TITLE + "\\s*(?:改名为|重命名为|重命名成|命名为|改成|改为)\\s*(.+)");
    private static final Pattern APPEND = pattern("(?:给|为|向)\\s*(?:笔记)?\\s*" + TITLE + "\\s*(?:追加|添加正文|补充)\\s*[:：]?\\s*(.+)");
    private static final Pattern MOVE = pattern("(?:移动|把|将)\\s*(?:笔记)?\\s*" + TITLE + "\\s*(?:移动到|移到|转到|到)\\s*(?:文件夹)?\\s*(.+)");
    private static final Pattern TAIL_PIN = pattern("(?:把|将)\\s*(?:笔记)?\\s*" + TITLE + "\\s*(置顶|取消置顶|删除)(?:掉)?");
    private static final Pattern PIN = pattern("(置顶|取消置顶|删除)\\s*(?:笔记)?\\s*[:：]?\\s*(.+)");
    private static final Pattern FIND = pattern("(打开|查找|查一下|搜索|总结|概括|分析)\\s*(?:笔记)?\\s*[:：]?\\s*(.*)");
    private static final Pattern TASK_ADD = pattern("(?:添加|新建|创建)(?:一条|一个)?待办\\s*[:：]?\\s*(.+)");

    interface Change {
        String execute();
    }

    interface Analysis {
        String analyze(String question, List<NoteStore.Note> notes, List<TaskStore.Task> tasks) throws Exception;
    }

    static final class Reply {
        final String text;
        final Change change;
        final Uri open;

        Reply(String text) {
            this(text, null, null);
        }

        Reply(String text, Change change, Uri open) {
            this.text = text;
            this.change = change;
            this.open = open;
        }
    }

    private final NoteStore notes;
    private final FolderStore folders;
    private final TaskStore tasks;

    AssistantEngine(NoteStore notes, FolderStore folders, TaskStore tasks) {
        this.notes = notes;
        this.folders = folders;
        this.tasks = tasks;
    }

    Reply answer(String input, Analysis analysis) {
        String text = clean(input);
        String plain = text.replaceAll("[，。！？!？?]$", "").trim();
        Matcher match = CREATE.matcher(plain);
        if (match.matches()) return createNote(match.group(1));
        match = TASK_ADD.matcher(plain);
        if (match.matches()) return createTask(match.group(1));
        match = RENAME.matcher(plain);
        if (match.matches()) return editNote(match.group(1), match.group(2), COLUMN_NAME_TITLE);
        match = APPEND.matcher(plain);
        if (match.matches()) return editNote(match.group(1), match.group(2), COLUMN_NAME_NOTE);
        match = TAIL_PIN.matcher(plain);
        if (match.matches()) return pinOrDelete(match.group(2), match.group(1));
        match = MOVE.matcher(plain);
        if (match.matches()) return move(match.group(1), match.group(2));
        match = PIN.matcher(plain);
        if (match.matches()) return pinOrDelete(match.group(1), match.group(2));

        if (plain.matches(".*(?:待办|任务).*") || plain.matches(".*(?:所有|全部|最近|已有|现有|我的|我写的|我记录的)(?:的)?笔记.*")
                || plain.matches(".*(?:分析|总结|概括|梳理|规划|安排)(?:一下)?(?:笔记)?$")) {
            return overview(plain, analysis);
        }
        match = FIND.matcher(plain);
        if (match.matches() && !clean(match.group(2)).isEmpty()) {
            return find(match.group(1), clean(match.group(2)), plain, analysis);
        }
        if (analysis != null) {
            return cloud(plain, Collections.emptyList(), Collections.emptyList(), analysis);
        }
        return new Reply("可以问我「分析待办」「总结笔记」或「查找笔记 项目」。"
                + "也可以说「新建笔记：会议｜记录讨论结果」或「置顶笔记 会议」。");
    }

    private Reply createNote(String payload) {
        String[] fields = payload.split("[|｜\\n]", 2);
        String title = clean(fields[0]);
        String body = fields.length > 1 ? fields[1].trim() : "";
        if (title.isEmpty() || title.length() > 120) {
            return new Reply("请给新笔记一个简短标题，例如「新建笔记：项目计划｜周五提交」。");
        }
        return noteDraft(title, body, "新建笔记《" + title + "》"
                + (body.isEmpty() ? "？" : "，正文为「" + snippet(body, 86) + "」。"));
    }

    Reply dictate(String words) {
        String body = DICTATION_PREFIX.matcher(words.trim()).replaceFirst("").trim();
        Matcher explicit = DICTATION_TITLE.matcher(body);
        String title;
        if (explicit.matches()) {
            title = snippet(explicit.group(1), 60);
            body = explicit.group(2).trim();
        } else {
            String[] parts = body.split("[，。！？；,!?;\n]", 2);
            title = snippet(parts.length > 0 ? parts[0] : body, 24);
        }
        if (title.isEmpty()) title = "语音笔记";
        if (body.isEmpty()) return new Reply("请说出要记录的内容。");
        return noteDraft(title, body, "笔记草稿《" + title + "》\n\n" + body);
    }

    private Reply noteDraft(String title, String body, String preview) {
        return new Reply(preview, () -> notes.save(null, null, title, body, FolderStore.ROOT, false) != null
                ? "已新建笔记《" + title + "》。" : "笔记没有保存成功。", null);
    }

    private Reply createTask(String payload) {
        String title = clean(payload);
        if (title.isEmpty() || title.length() > 160) {
            return new Reply("请说出要添加的待办名称。");
        }
        return new Reply("添加待办「" + title + "」？", () -> tasks.save(null, title, 0) > 0
                ? "已添加待办「" + title + "」。" : "待办没有保存成功。", null);
    }

    private Reply editNote(String title, String value, String column) {
        List<NoteStore.Note> matches = candidates(title);
        if (matches.size() != 1) return selectionNeeded(matches, clean(title));
        NoteStore.Note note = matches.get(0);
        String replacement = clean(value);
        if (replacement.isEmpty() || (COLUMN_NAME_TITLE.equals(column) && replacement.length() > 120)) {
            return new Reply("请提供有效的新标题或要补充的正文。");
        }
        boolean rename = COLUMN_NAME_TITLE.equals(column);
        ContentValues values = new ContentValues();
        values.put(column, rename || note.body.isEmpty() ? replacement : note.body + "\n" + replacement);
        String label = rename ? "重命名为《" + replacement + "》" : "追加「" + snippet(replacement, 86) + "」";
        return proposal(note, label, values);
    }

    private Reply move(String title, String target) {
        List<NoteStore.Note> matches = candidates(title);
        if (matches.size() != 1) return selectionNeeded(matches, clean(title));
        String destination = clean(target).replaceFirst("文件夹$", "").trim();
        long folderId = FolderStore.ROOT;
        if (!destination.equals("未分类")) {
            FolderStore.Tree tree = folders.tree();
            List<FolderStore.Folder> destinations = new ArrayList<>();
            for (FolderStore.Folder folder : tree.folders) {
                if (folder.name.equalsIgnoreCase(destination) || tree.path(folder).equalsIgnoreCase(destination)) {
                    destinations.add(folder);
                }
            }
            if (destinations.size() != 1) {
                return new Reply(destinations.isEmpty() ? "没有找到这个文件夹。"
                        : "有多个同名文件夹，请给出完整路径，例如「学习 / Android」。");
            }
            folderId = destinations.get(0).id;
        }
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME_FOLDER, folderId);
        return proposal(matches.get(0), "移动到「" + destination + "」", values);
    }

    private Reply pinOrDelete(String verb, String title) {
        List<NoteStore.Note> matches = candidates(title);
        if (matches.size() != 1) return selectionNeeded(matches, clean(title));
        ContentValues values = null;
        if (!verb.equals("删除")) {
            values = new ContentValues();
            values.put(COLUMN_NAME_PINNED, verb.equals("置顶") ? 1 : 0);
        }
        return proposal(matches.get(0), verb, values);
    }

    private Reply proposal(NoteStore.Note note, String action, ContentValues values) {
        String message = "对笔记《" + note.title + "》执行「" + action + "」？";
        if (values == null) message += " 笔记会移到最近删除，60 天内可恢复。";
        return new Reply(message, () -> notes.applyAssistantChange(note, values)
                ? "已完成「" + action + "」。" : "这条笔记已变化，请重新发出操作指令。", null);
    }

    private List<NoteStore.Note> candidates(String title) {
        String keyword = clean(title);
        if (keyword.isEmpty()) return Collections.emptyList();
        List<NoteStore.Note> exact = notes.assistantNotes(keyword, true, true, 4);
        return exact.isEmpty() ? notes.assistantNotes(keyword, true, false, 4) : exact;
    }

    private Reply find(String verb, String keyword, String question, Analysis analysis) {
        List<NoteStore.Note> matches = candidates(keyword);
        if (matches.isEmpty() && !verb.equals("打开")) {
            matches = notes.assistantNotes(keyword, false, false, 5);
        }
        if (matches.isEmpty()) return selectionNeeded(matches, keyword);
        boolean summarize = verb.equals("总结") || verb.equals("概括") || verb.equals("分析");
        if (summarize && analysis != null) {
            return cloud(question, matches, Collections.emptyList(), analysis);
        }
        if (matches.size() == 1) {
            NoteStore.Note note = matches.get(0);
            String body = snippet(note.body, summarize ? 260 : 110);
            return new Reply("《" + note.title + "》" + (body.isEmpty() ? "的正文为空。" : "\n" + body),
                    null, NoteStore.uri(note.id));
        }
        return selectionNeeded(matches, keyword);
    }

    private Reply selectionNeeded(List<NoteStore.Note> matches, String keyword) {
        if (matches.isEmpty()) return new Reply("没有找到匹配「" + keyword + "」的可用笔记。");
        StringBuilder names = new StringBuilder("找到多条笔记，请提供可区分的标题");
        for (NoteStore.Note note : matches) names.append("\n• ").append(note.title);
        return new Reply(names.toString());
    }

    private Reply overview(String question, Analysis analysis) {
        List<TaskStore.Task> allTasks = tasks.tasks(true);
        List<NoteStore.Note> recent = notes.assistantNotes("", false, false, 8);
        boolean aboutNotes = question.contains("笔记");
        boolean aboutTasks = question.contains("待办") || question.contains("任务");
        if (analysis != null) {
            List<TaskStore.Task> taskSample = allTasks.subList(0, Math.min(allTasks.size(), 12));
            return cloud(question, aboutTasks && !aboutNotes ? Collections.emptyList() : recent,
                    aboutNotes && !aboutTasks ? Collections.emptyList() : taskSample, analysis);
        }
        if (aboutNotes && !aboutTasks) {
            return new Reply(noteSummary(recent));
        }
        String tasks = taskSummary(allTasks);
        return new Reply(aboutNotes ? tasks + "\n\n" + noteSummary(recent) : tasks);
    }

    private String noteSummary(List<NoteStore.Note> recent) {
        if (recent.isEmpty()) return "暂时没有可分析的笔记。";
        StringBuilder summary = new StringBuilder("优先关注置顶及较新的笔记");
        for (NoteStore.Note note : recent.subList(0, Math.min(recent.size(), 4))) {
            summary.append("\n• ").append(note.title);
            if (note.priority > 0) summary.append("（重要度 ").append(note.priority).append("）");
            String body = snippet(note.body, 78);
            if (!body.isEmpty()) summary.append(" · ").append(body);
        }
        return summary.toString();
    }

    private String taskSummary(List<TaskStore.Task> allTasks) {
        int pending = 0, overdue = 0;
        StringBuilder next = new StringBuilder();
        long now = System.currentTimeMillis();
        for (TaskStore.Task task : allTasks) {
            if (task.done) continue;
            if (task.due > 0 && task.due < now) overdue++;
            if (++pending <= 4) {
                next.append("\n• ").append(task.title);
                if (task.due > 0) next.append(" · ").append(DateFormat.getDateInstance().format(new Date(task.due)));
            }
        }
        return pending == 0 ? "当前没有未完成的待办。" : "还有 " + pending + " 条待办。"
                + (overdue == 0 ? "" : "其中 " + overdue + " 条已逾期。")
                + "\n建议先处理以下事项" + next;
    }

    private Reply cloud(String question, List<NoteStore.Note> recent, List<TaskStore.Task> pending, Analysis analysis) {
        try {
            return new Reply(analysis.analyze(question, recent, pending));
        } catch (Exception failure) {
            return new Reply("联网分析暂未返回结果，请检查网络和百炼设置。");
        }
    }

    static String snippet(String value, int max) {
        String text = value.trim().replaceAll("\\s+", " ");
        int end = text.offsetByCodePoints(0, Math.min(max, text.codePointCount(0, text.length())));
        return end == text.length() ? text : text.substring(0, end) + "…";
    }

    private static String clean(String value) {
        return value.trim().replaceFirst("^[《“「]+", "").replaceFirst("[》”」]+$", "").trim();
    }

    private static Pattern pattern(String body) {
        return Pattern.compile(PREFIX + body + "$", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    }
}
