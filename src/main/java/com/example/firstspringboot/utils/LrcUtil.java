package com.example.firstspringboot.utils;

import java.util.List;
import java.util.regex.Pattern;

/**
 * LRC 工具：时间戳格式化、时间戳歌词识别、LRC 与纯文本互转
 */
public class LrcUtil {

    /** 行内时间戳，例如 [00:12.34]、[0:12] */
    private static final Pattern TIMESTAMP =
            Pattern.compile("\\[\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?]");

    /** LRC 元数据标签，例如 [ti:标题]、[ar:歌手]、[offset:+500]；以字母开头，与时间戳天然区分 */
    private static final Pattern METADATA_TAG =
            Pattern.compile("\\[[a-zA-Z][a-zA-Z0-9]*:[^\\]]*]");

    /** 发布时间戳允许分钟为一到三位。 */
    private static final Pattern PUBLISHED_LINE =
            Pattern.compile("\\[\\d{1,3}:[0-5]\\d(?:[.:]\\d{1,3})?]\\s*\\S.*");

    private LrcUtil() {
    }

    /** 检查每个歌词正文行是否符合后端的发布时间戳格式，纯元数据行（如 [ti:]）会被跳过。 */
    public static boolean hasTimingsForAllLines(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        // 注意不能用空流 allMatch：只剩元数据行时内容为空，应判定为"无词"而非空真通过
        List<String> content = text.lines().map(String::strip)
                .filter(line -> !line.isEmpty())
                // 整行只有元数据标签（如 [offset:+500]）不算歌词行
                .filter(line -> !METADATA_TAG.matcher(line).replaceAll("").isBlank())
                .toList();
        return !content.isEmpty()
                && content.stream().allMatch(line -> PUBLISHED_LINE.matcher(line).matches());
    }

    /** 秒 -> [mm:ss.xx] */
    public static String format(double seconds) {
        if (seconds < 0) {
            seconds = 0;
        }
        int totalCentis = (int) Math.round(seconds * 100);
        int minutes = totalCentis / 6000;
        int secs = (totalCentis % 6000) / 100;
        int centis = totalCentis % 100;
        return String.format("[%02d:%02d.%02d]", minutes, secs, centis);
    }

    /** LRC/纯文本 -> 纯文本（每行一句），用作对齐的已知输入；时间戳与元数据标签一并剥离。 */
    public static String stripToRaw(String lrcOrPlain) {
        if (lrcOrPlain == null || lrcOrPlain.isBlank()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String line : lrcOrPlain.split("\\r\\n|[\\r\\n]")) {
            String t = METADATA_TAG.matcher(line).replaceAll("");
            t = TIMESTAMP.matcher(t).replaceAll("").strip();
            if (!t.isEmpty()) {
                sb.append(t).append('\n');
            }
        }
        return sb.toString().strip();
    }

    public static boolean hasConflictingText(String lrc, String reference) {
        if (reference.isBlank()) {
            return false;
        }
        String text = stripToRaw(lrc);
        return !text.isBlank() && !text.equals(reference);
    }
}
