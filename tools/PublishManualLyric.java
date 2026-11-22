import com.example.firstspringboot.utils.LrcUtil;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;

/** Generates SQL to publish an LRC already checked against the recording. */
class PublishManualLyric {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: PublishManualLyric <song-id> <confirmed-lrc-file>");
        }
        long songId = Long.parseLong(args[0]);
        if (songId <= 0) {
            throw new IllegalArgumentException("Song ID must be positive");
        }
        String lrc = Files.readString(Path.of(args[1]), StandardCharsets.UTF_8);
        if (lrc.startsWith("\uFEFF")) {
            lrc = lrc.substring(1);
        }
        String raw = LrcUtil.stripToRaw(lrc);
        if (raw.isBlank() || !LrcUtil.hasTimingsForAllLines(lrc)) {
            throw new IllegalArgumentException("Every lyric line must have a timestamp and lyric text");
        }

        System.out.printf("""
                SET @manual_lrc = CONVERT(X'%s' USING utf8mb4);
                SET @manual_raw = CONVERT(X'%s' USING utf8mb4);
                INSERT INTO song_lyric (song_id, lrc_content, raw_content, source)
                VALUES (%d, @manual_lrc, @manual_raw, 'manual')
                ON DUPLICATE KEY UPDATE lrc_content = @manual_lrc,
                    raw_content = @manual_raw, source = 'manual';
                """, hex(lrc), hex(raw), songId);
    }

    private static String hex(String text) {
        return HexFormat.of().formatHex(text.getBytes(StandardCharsets.UTF_8));
    }
}
