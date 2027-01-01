package com.example.firstspringboot.vo;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoCompatibilityTest {

    private static final String SNAPSHOT_V2 = """
            {
              "year": 2024, "version": 2, "mode": "SNAPSHOT", "generatedAt": "2025-02-01T10:00:00",
              "empty": false,
              "stats": {
                "year": 2024, "listeningDays": 1, "totalDurationSeconds": 75, "totalPlayCount": 1,
                "repeatPlayCount": 0, "songCount": 1,
                "favoriteArtist": {"artist": "B", "playCount": 1, "seconds": 75},
                "topSongs": [{"songId": 7, "name": "A", "artist": "B", "playCount": 1, "seconds": 75}],
                "daily": {"2024-02-29": {"seconds": 75, "playCount": 1}},
                "monthly": {"2": {"seconds": 75, "playCount": 1}},
                "seasonal": {}, "timePeriods": {}, "genres": {},
                "coverage": {
                  "trackedSeconds": 75, "unsplitSessionSeconds": 0, "legacySeconds": 0,
                  "firstTrackedDate": "2024-02-29", "lastTrackedDate": "2024-02-29", "missingGenreSeconds": 75
                },
                "latestNightPlay": {"songId": 7, "name": "A", "lastPlayedAt": "2024-02-29T01:30:00"}
              }
            }
            """;

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final ObjectReader snapshots = json.readerFor(AnnualReportSnapshotVO.class)
            .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES);

    @Test
    void keepsStoredSnapshotFormatAndTypedDateKeys() throws Exception {
        AnnualReportSnapshotVO snapshot = snapshots.readValue(SNAPSHOT_V2);
        var day = LocalDate.of(2024, 2, 29);
        assertThat(snapshot.getStats().getDaily().get(day).getSeconds()).isEqualTo(75);
        assertThat(snapshot.getStats().getMonthly().get(2).getPlayCount()).isOne();
        assertThat(snapshot.getStats().getLatestNightPlay().getLastPlayedAt()).isEqualTo(day.atTime(1, 30));
        assertThat(json.readTree(json.writeValueAsString(snapshot))).isEqualTo(json.readTree(SNAPSHOT_V2));
    }

    @Test
    void rejectsMissingNestedCountEvenWhenZeroIsValid() throws Exception {
        var incomplete = json.readTree(SNAPSHOT_V2);
        ((ObjectNode) incomplete.at("/stats/coverage")).remove("legacySeconds");
        assertThatThrownBy(() -> snapshots.readValue(incomplete))
                .isInstanceOf(MismatchedInputException.class)
                .hasMessageContaining("legacySeconds");
    }

    @Test
    void keepsTokensAndSignedUrlsInJsonButOutOfToString() {
        var login = new LoginVO();
        login.setAccessToken("login-access");
        login.setRefreshToken("login-refresh");
        assertSensitiveField(login, "accessToken", "login-access");
        assertSensitiveField(login, "refreshToken", "login-refresh");

        var refresh = new RefreshTokenVO();
        refresh.setAccessToken("rotated-access");
        refresh.setRefreshToken("rotated-refresh");
        assertSensitiveField(refresh, "accessToken", "rotated-access");
        assertSensitiveField(refresh, "refreshToken", "rotated-refresh");

        var playback = new SongPlayUrlVO();
        playback.setUrl("https://example.com/play?signature=play-secret");
        assertSensitiveField(playback, "url", playback.getUrl());

        var upload = new PresignUploadVO();
        upload.setUploadUrl("https://example.com/upload?signature=upload-secret");
        assertSensitiveField(upload, "uploadUrl", upload.getUploadUrl());
    }

    private void assertSensitiveField(Object response, String field, String value) {
        assertThat(response.toString()).doesNotContain(value);
        assertThat(json.valueToTree(response).path(field).textValue()).isEqualTo(value);
    }
}
