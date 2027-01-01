package com.example.firstspringboot.utils;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.vo.SongRecommendationVO;
import com.example.firstspringboot.vo.SongVO;
import com.example.firstspringboot.vo.ThemeSearchVO.Intent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ThemeIntentUtil {

    private static final Map<String, List<String>> LANGUAGE = tags(
            "中文", "中文|国语|华语|普通话|chinese|mandarin",
            "粤语", "粤语|广东话|cantonese",
            "英语", "英语|英文|english|英语歌",
            "日语", "日语|日文|japanese",
            "韩语", "韩语|韩文|korean",
            "纯音乐", "纯音乐|器乐|instrumental");
    private static final Map<String, List<String>> TEMPO = tags(
            "舒缓", "舒缓|缓慢|慢节奏|慢歌|轻柔|柔和|抒情|慢板|慢速|slow|soft|gentle|ballad|ambient|lullaby",
            "轻快", "轻快|欢快|轻松跳跃|upbeat|bouncy",
            "快节奏", "快节奏|快歌|动感|劲爆|快板|快速|激烈|高速|fast|energetic|edm");
    private static final Map<String, List<String>> SCENE = tags(
            "夜晚散步", "夜晚散步|夜间散步|夜跑散步|夜路|夜色|星空|night|evening|月光",
            "散步", "散步|漫步|步行|walk|walking",
            "夜晚", "夜晚|夜间|晚上|深夜|夜色|夜曲|星空|月光|night|evening|nocturne",
            "学习工作", "学习|读书|写作业|工作|专注|study|focus|work",
            "助眠", "助眠|睡前|睡觉|睡眠|失眠|摇篮曲|sleep|lullaby",
            "运动", "运动|跑步|健身|训练|workout|running|fitness",
            "通勤旅行", "通勤|地铁|旅行|旅途|自驾|road trip|travel|commute",
            "冥想", "冥想|瑜伽|呼吸|meditation|yoga");
    private static final Map<String, List<String>> MOOD = tags(
            "放松", "放松|舒缓|治愈|平静|宁静|安静|温柔|舒心|relax|calm|peaceful|soothing|gentle|soft|ambient|冥想",
            "开心", "开心|快乐|欢快|愉快|喜悦|happy|cheerful",
            "伤感", "伤感|伤心|悲伤|失恋|忧郁|难过|sad|melancholy",
            "热血", "热血|励志|激昂|振奋|激情|兴奋|uplifting|powerful|energetic");

    private ThemeIntentUtil() {
    }

    public static Intent parse(String query) {
        String text = normalize(query);
        String scene = contains(text, SCENE.get("夜晚"))
                && contains(text, SCENE.get("散步"))
                ? "夜晚散步" : firstMatch(text, SCENE);
        return new Intent(firstMatch(text, LANGUAGE), firstMatch(text, TEMPO),
                scene, firstMatch(text, MOOD));
    }

    public static String title(Intent intent, String query) {
        List<String> parts = new ArrayList<>();
        for (String value : Arrays.asList(intent.getScene(), intent.getTempo(), intent.getMood(), intent.getLanguage())) {
            if (value != null) {
                parts.add(value);
            }
        }
        String title = parts.isEmpty() ? query.strip() : String.join(" · ", parts);
        return title.substring(0, Math.min(48, title.length())) + "歌单";
    }

    public static List<String> candidateTerms(Intent intent, String query) {
        Set<String> terms = new LinkedHashSet<>();
        for (List<String> values : List.of(
                terms(LANGUAGE, intent.getLanguage()), terms(TEMPO, intent.getTempo()),
                terms(SCENE, intent.getScene()), terms(MOOD, intent.getMood()))) {
            terms.addAll(values);
        }
        if ("夜晚散步".equals(intent.getScene())) {
            terms.addAll(SCENE.get("夜晚"));
            terms.addAll(SCENE.get("散步"));
        }
        terms.addAll(keywords(query));
        return terms.stream().filter(word -> !word.isBlank()).limit(64).toList();
    }

    public static SongRecommendationVO score(Intent intent, String query, Song song, String lyrics, Double similarity) {
        String genre = normalize(song.getGenre());
        String metadata = normalize(String.join(" ", nonNull(song.getName()), nonNull(song.getArtist()),
                nonNull(song.getAlbum()), nonNull(song.getGenre())));
        String content = metadata + " " + normalize(lyrics);
        List<String> reasons = new ArrayList<>();
        int expected = 0;
        double matched = 0;

        if (intent.getLanguage() != null) {
            expected++;
            if (!languageMatches(intent.getLanguage(), genre, lyrics)) {
                return null;
            }
            matched++;
            reasons.add(intent.getLanguage() + "语种线索");
        }
        if (intent.getTempo() != null) {
            expected++;
            String knownTempo = firstMatch(genre, TEMPO);
            if (knownTempo != null && !knownTempo.equals(intent.getTempo())) {
                return null;
            }
            if (contains(content, TEMPO.get(intent.getTempo()))) {
                matched++;
                reasons.add(intent.getTempo() + "节奏线索");
            }
        }
        if (intent.getScene() != null) {
            expected++;
            if (contains(content, SCENE.get(intent.getScene()))
                    || "夜晚散步".equals(intent.getScene()) && contains(content, SCENE.get("散步"))) {
                matched++;
                reasons.add(intent.getScene() + "场景线索");
            }
        }
        if (intent.getMood() != null) {
            expected++;
            if (contains(content, MOOD.get(intent.getMood()))) {
                matched++;
                reasons.add(intent.getMood() + "情绪线索");
            }
        }
        boolean keywordMatch = keywords(query).stream().anyMatch(content::contains);
        if (keywordMatch) {
            reasons.add("关键词匹配");
        }
        double semantic = similarity == null || similarity < 0.60 ? 0 : similarity;
        double languageMatch = intent.getLanguage() == null ? 0 : 1;
        boolean substantive = matched > languageMatch || keywordMatch;
        if (!substantive && semantic == 0 && (expected != 1 || languageMatch == 0)) {
            return null;
        }
        if (semantic > 0) {
            reasons.add("语义相似");
        }
        double lexical = expected == 0 ? (keywordMatch ? 1 : 0)
                : Math.min(1, (matched + (keywordMatch ? 0.5 : 0)) / expected);
        double score = semantic == 0 ? lexical : 0.65 * lexical + 0.35 * semantic;
        return new SongRecommendationVO(SongVO.from(song), String.join(" · ", reasons), score);
    }

    private static boolean languageMatches(String requested, String genre, String lyric) {
        String known = firstMatch(genre, LANGUAGE);
        if (known != null) {
            return requested.equals(known) || "中文".equals(requested) && "粤语".equals(known);
        }
        // 仅凭歌手名与歌名的文字类型无法确认演唱语言。
        if (lyric == null || lyric.isBlank()) {
            return false;
        }
        long han = lyric.codePoints().filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN).count();
        long kana = lyric.codePoints().filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HIRAGANA
                || Character.UnicodeScript.of(c) == Character.UnicodeScript.KATAKANA).count();
        long hangul = lyric.codePoints().filter(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.HANGUL).count();
        long latin = lyric.codePoints().filter(c -> Character.isLetter(c)
                && Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN).count();
        return switch (requested) {
            case "中文" -> han >= 3 && kana == 0 && hangul == 0 && han >= latin;
            case "日语" -> kana >= 2 && hangul == 0;
            case "韩语" -> hangul >= 2 && kana == 0;
            // 拉丁字母无法单独确定英语歌曲，需依赖明确的语种标签。
            default -> false;
        };
    }

    private static List<String> keywords(String query) {
        String text = normalize(query).replaceAll(
                "推荐|找|想听|适合|请给我|给我|帮我|一首|几首|一些|一个人|的歌曲|的音乐|中文歌|英文歌|听歌|歌曲|音乐|[的听歌]", " ");
        for (Map<String, List<String>> group : List.of(LANGUAGE, TEMPO, SCENE, MOOD)) {
            for (List<String> synonyms : group.values()) {
                for (String term : synonyms) text = text.replace(term, " ");
            }
        }
        return Arrays.stream(text.split("[\\s\\p{Punct}，。！？、；：]+"))
                .filter(term -> term.length() >= 2).distinct().limit(8).toList();
    }

    private static String firstMatch(String text, Map<String, List<String>> options) {
        return options.entrySet().stream().filter(entry -> contains(text, entry.getValue()))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    private static boolean contains(String text, List<String> words) {
        return words.stream().anyMatch(text::contains);
    }

    private static List<String> terms(Map<String, List<String>> group, String value) {
        return value == null ? List.of() : group.getOrDefault(value, List.of());
    }

    private static String normalize(String value) {
        return nonNull(value).strip().toLowerCase(Locale.ROOT);
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }

    private static Map<String, List<String>> tags(String... entries) {
        Map<String, List<String>> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put(entries[i], List.of(entries[i + 1].split("\\|")));
        }
        return map;
    }
}
