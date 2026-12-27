package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.AnnualListeningRow;
import com.example.firstspringboot.vo.AnnualPortrait.Source;
import com.example.firstspringboot.vo.AnnualPortrait.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AnnualPortraitServiceTest {
    private final AnnualMessageClient client = mock(AnnualMessageClient.class);
    private final AnnualPortraitService service = new AnnualPortraitService(client);

    private AnnualListeningRow row(int day, int hour, long id, String genre, long seconds, long plays) {
        return new AnnualListeningRow(LocalDate.of(2024, 3, day), hour, id, "私人歌名", "私人歌手",
                genre, seconds, plays, seconds, 0L, null);
    }

    @Test
    void requiresBothDaysAndPlaysAndNeverCallsModelForSparseData() {
        var a = row(1, 4, 1, "民谣", 30, 3);
        var b = row(2, 5, 2, "民谣", 30, 3);
        var empty = service.describe(AnnualListeningService.aggregate(2024, List.of()));
        assertThat(empty.message()).contains("没有听歌记录");
        for (var rows : List.of(List.of(a, b, row(2, 6, 3, null, 30, 4)),
                List.of(a, b, row(3, 6, 3, null, 30, 3)))) {
            var result = service.describe(AnnualListeningService.aggregate(2024, rows));
            assertThat(result.sufficientData()).isFalse();
            assertThat(result.tags()).isEmpty();
            assertThat(result.source()).isEqualTo(Source.TEMPLATE);
        }
        verifyNoInteractions(client);
    }

    @Test
    void includesThresholdsAndPolishesOnlyGenericDraftOnce() {
        var stats = AnnualListeningService.aggregate(2024, List.of(
                row(1, 4, 1, "民谣", 30, 6), row(2, 5, 2, "摇滚", 20, 1),
                row(3, 6, 3, null, 20, 1), row(3, 7, 4, null, 20, 1), row(3, 8, 5, null, 10, 1)));
        when(client.polish(anyString())).thenReturn(Optional.of("愿音乐伴你安然入梦。"));
        var portrait = service.describe(stats);
        assertThat(portrait.tags()).extracting(Tag::label).containsExactly("深夜听众", "循环听众", "偏爱民谣");
        assertThat(portrait.tags()).extracting(Tag::numerator).containsExactly(30L, 5L, 30L);
        assertThat(portrait.tags()).extracting(Tag::denominator).containsExactly(100L, 10L, 50L);
        assertThat(portrait.source()).isEqualTo(Source.AI);
        assertThat(portrait.message()).isEqualTo("2024 年，你有 3 天在听歌，有效播放 10 次。愿音乐伴你安然入梦。");
        assertThat(service.describe(stats)).isEqualTo(portrait);
        verify(client).polish("愿熟悉的旋律陪你度过静谧的夜晚。");
        verifyNoMoreInteractions(client);
    }

    @Test
    void noArbitraryFavoriteForTiesOrPoorCoverageAndNoModelDependency() {
        for (int missing : List.of(50, 51)) {
            var stats = AnnualListeningService.aggregate(2024, List.of(
                    row(1, 4, 1, "民谣", 25, 5), row(2, 5, 2, "摇滚", 25, 1),
                    row(3, 6, 3, null, missing, 1), row(3, 7, 4, null, 0, 1),
                    row(3, 8, 5, null, 0, 1), row(3, 9, 6, null, 0, 1)));
            var portrait = service.describe(stats);
            assertThat(portrait.source()).isEqualTo(Source.TEMPLATE);
            assertThat(portrait.tags()).extracting(Tag::label).containsExactlyElementsOf(missing == 50
                    ? List.of("非深夜为主", "探索听众", "多元曲风") : List.of("非深夜为主", "探索听众"));
        }
        verify(client).polish(anyString());
    }
}
