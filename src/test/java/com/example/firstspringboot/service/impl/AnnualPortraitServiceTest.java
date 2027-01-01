package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.dto.AnnualListeningRowDTO;
import com.example.firstspringboot.vo.AnnualPortraitVO.Source;
import com.example.firstspringboot.vo.AnnualPortraitVO.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AnnualPortraitServiceTest {
    private final AnnualMessageClient client = mock(AnnualMessageClient.class);
    private final UserListeningService service = new UserListeningServiceImpl(null, null, null, null, client);

    private AnnualListeningRowDTO row(int day, int hour, long id, String genre, long seconds, long plays) {
        return new AnnualListeningRowDTO(LocalDate.of(2024, 3, day), hour, id, "私人歌名", "私人歌手",
                genre, seconds, plays, seconds, 0L, null);
    }

    @Test
    void requiresBothDaysAndPlaysAndNeverCallsModelForSparseData() {
        var a = row(1, 4, 1, "民谣", 30, 3);
        var b = row(2, 5, 2, "民谣", 30, 3);
        var empty = service.describe(UserListeningServiceImpl.aggregate(2024, List.of()));
        assertThat(empty.getMessage()).contains("没有听歌记录");
        for (var rows : List.of(List.of(a, b, row(2, 6, 3, null, 30, 4)),
                List.of(a, b, row(3, 6, 3, null, 30, 3)))) {
            var result = service.describe(UserListeningServiceImpl.aggregate(2024, rows));
            assertThat(result.isSufficientData()).isFalse();
            assertThat(result.getTags()).isEmpty();
            assertThat(result.getSource()).isEqualTo(Source.TEMPLATE);
        }
        verifyNoInteractions(client);
    }

    @Test
    void includesThresholdsAndPolishesOnlyGenericDraftOnce() {
        var stats = UserListeningServiceImpl.aggregate(2024, List.of(
                row(1, 4, 1, "民谣", 30, 6), row(2, 5, 2, "摇滚", 20, 1),
                row(3, 6, 3, null, 20, 1), row(3, 7, 4, null, 20, 1), row(3, 8, 5, null, 10, 1)));
        when(client.polish(anyString())).thenReturn(Optional.of("愿音乐伴你安然入梦。"));
        var portrait = service.describe(stats);
        assertThat(portrait.getTags()).extracting(Tag::getLabel).containsExactly("深夜听众", "循环听众", "偏爱民谣");
        assertThat(portrait.getTags()).extracting(Tag::getNumerator).containsExactly(30L, 5L, 30L);
        assertThat(portrait.getTags()).extracting(Tag::getDenominator).containsExactly(100L, 10L, 50L);
        assertThat(portrait.getSource()).isEqualTo(Source.AI);
        assertThat(portrait.getMessage()).isEqualTo("2024 年，你有 3 天在听歌，有效播放 10 次。愿音乐伴你安然入梦。");
        assertThat(service.describe(stats)).isEqualTo(portrait);
        verify(client).polish("愿熟悉的旋律陪你度过静谧的夜晚。");
        verifyNoMoreInteractions(client);
    }

    @Test
    void noArbitraryFavoriteForTiesOrPoorCoverageAndNoModelDependency() {
        for (int missing : List.of(50, 51)) {
            var stats = UserListeningServiceImpl.aggregate(2024, List.of(
                    row(1, 4, 1, "民谣", 25, 5), row(2, 5, 2, "摇滚", 25, 1),
                    row(3, 6, 3, null, missing, 1), row(3, 7, 4, null, 0, 1),
                    row(3, 8, 5, null, 0, 1), row(3, 9, 6, null, 0, 1)));
            var portrait = service.describe(stats);
            assertThat(portrait.getSource()).isEqualTo(Source.TEMPLATE);
            assertThat(portrait.getTags()).extracting(Tag::getLabel).containsExactlyElementsOf(missing == 50
                    ? List.of("非深夜为主", "探索听众", "多元曲风") : List.of("非深夜为主", "探索听众"));
        }
        verify(client).polish(anyString());
    }
}
