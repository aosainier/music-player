package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.AnnualListeningStats;
import com.example.firstspringboot.vo.AnnualPortrait;
import com.example.firstspringboot.vo.AnnualPortrait.Source;
import com.example.firstspringboot.vo.AnnualPortrait.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class AnnualPortraitService {
    private final AnnualMessageClient client;
    private final Map<String, Greeting> greetings = new ConcurrentHashMap<>();
    private record Greeting(Optional<String> text, Instant expires) {}

    public AnnualPortrait describe(AnnualListeningStats stats) {
        long plays = stats.totalPlayCount();
        long seconds = stats.totalDurationSeconds();
        if (plays == 0 && seconds == 0) {
            return new AnnualPortrait(false, List.of(), "这一年还没有听歌记录。下次想听什么？", Source.TEMPLATE);
        }
        String summary = "%d 年，你有 %d 天在听歌，有效播放 %d 次。"
                .formatted(stats.year(), stats.listeningDays(), plays);
        if (stats.listeningDays() < 3 || plays < 10) {
            return new AnnualPortrait(false, List.of(), summary + "听满 3 天且有效播放达到 10 次后，就能看到音乐画像。", Source.TEMPLATE);
        }

        var tags = new ArrayList<Tag>();
        long night = stats.timePeriods().get("深夜").seconds();
        boolean late = night * 100 >= seconds * 30;
        tags.add(new Tag("NIGHT", late ? "深夜听众" : "非深夜为主", night, seconds,
                "北京时间 00:00 至 05:00 前的收听时长占全年收听时长的 " + percent(night, seconds) + "。"));
        long repeats = stats.repeatPlayCount();
        boolean loyal = repeats * 2 >= plays;
        tags.add(new Tag("REPLAY", loyal ? "循环听众" : "探索听众", repeats, plays,
                "每首歌扣除本年首次有效播放，复听 " + repeats + " 次，占有效播放的 " + percent(repeats, plays) + "。"));
        addGenre(stats, tags);

        String draft = late
                ? (loyal ? "愿熟悉的旋律陪你度过静谧的夜晚。" : "愿你在夜色里遇见让人心动的新声音。")
                : (loyal ? "愿你每次重听喜欢的歌，都能听见新的细节。" : "愿新的旋律带给你意想不到的惊喜。");
        var polished = greeting(draft);
        return new AnnualPortrait(true, List.copyOf(tags), summary + polished.orElse(draft),
                polished.isPresent() ? Source.AI : Source.TEMPLATE);
    }

    private static void addGenre(AnnualListeningStats stats, List<Tag> tags) {
        long known = stats.totalDurationSeconds() - stats.coverage().missingGenreSeconds();
        if (known * 2 < stats.totalDurationSeconds()) return;
        long highest = stats.genres().entrySet().stream().filter(e -> !"未标注".equals(e.getKey()))
                .mapToLong(e -> e.getValue().seconds()).max().orElse(0);
        var leaders = stats.genres().entrySet().stream()
                .filter(e -> !"未标注".equals(e.getKey()) && e.getValue().seconds() == highest)
                .map(Map.Entry::getKey).toList();
        boolean favorite = leaders.size() == 1 && highest * 2 >= known;
        tags.add(new Tag("GENRE", favorite ? "偏爱" + leaders.get(0) : "多元曲风", highest, known,
                "在已标注曲风的收听时长中，" + (favorite ? leaders.get(0) : "占比最高的曲风")
                        + "占 " + percent(highest, known) + "。"));
    }

    private static String percent(long part, long total) {
        return String.format(Locale.ROOT, "%.1f%%", part * 100.0 / total);
    }

    // 仅四种固定草稿。相同草稿共用润色结果，不缓存用户数据，失败后短暂退避。
    private Optional<String> greeting(String draft) {
        return greetings.compute(draft, (key, prior) -> {
            if (prior != null && Instant.now().isBefore(prior.expires())) return prior;
            var result = client.polish(key);
            return new Greeting(result, Instant.now().plusSeconds(result.isPresent() ? 86400 : 60));
        }).text();
    }
}
