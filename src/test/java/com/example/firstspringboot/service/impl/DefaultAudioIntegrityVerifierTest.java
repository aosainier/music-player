package com.example.firstspringboot.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class DefaultAudioIntegrityVerifierTest {

    private final DefaultAudioIntegrityVerifier verifier = new DefaultAudioIntegrityVerifier();

    @TempDir
    Path tempDir;

    @Test
    void acceptsValidMagicHeadersForMp3FlacAndWav() {
        byte[] id3Mp3 = {'I', 'D', '3', 3, 0, 0, 0, 0, 0, 0};
        byte[] syncMp3 = {(byte) 0xFF, (byte) 0xFB, (byte) 0x90, 0x00};
        byte[] flac = {'f', 'L', 'a', 'C', 0, 0, 0, 0x22};
        byte[] wav = {'R', 'I', 'F', 'F', 0x24, 0, 0, 0, 'W', 'A', 'V', 'E'};

        assertThatCode(() -> verifier.validateHeader(id3Mp3, "mp3")).doesNotThrowAnyException();
        assertThatCode(() -> verifier.validateHeader(syncMp3, "mp3")).doesNotThrowAnyException();
        assertThatCode(() -> verifier.validateHeader(flac, "flac")).doesNotThrowAnyException();
        assertThatCode(() -> verifier.validateHeader(wav, "wav")).doesNotThrowAnyException();
    }

    @Test
    void rejectsDisguisedOrMismatchedHeaders() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
        byte[] text = "not an audio file at all".getBytes();
        byte[] flac = {'f', 'L', 'a', 'C', 0, 0, 0, 0x22};

        assertThatIllegalArgumentException().isThrownBy(() -> verifier.validateHeader(png, "mp3"));
        assertThatIllegalArgumentException().isThrownBy(() -> verifier.validateHeader(text, "wav"));
        assertThatIllegalArgumentException().isThrownBy(() -> verifier.validateHeader(flac, "mp3"));
        assertThatIllegalArgumentException().isThrownBy(() -> verifier.validateHeader(new byte[]{1, 2}, "mp3"));
    }

    @Test
    void validatesParseableWavAndRejectsCorruptFile() throws Exception {
        Path validWav = tempDir.resolve("valid.wav");
        Files.write(validWav, createMinimalPcmWav(8000, 160));
        assertThatCode(() -> verifier.validateParseable(validWav, "wav")).doesNotThrowAnyException();

        Path corruptMp3 = tempDir.resolve("corrupt.mp3");
        Files.writeString(corruptMp3, "ID3-fake-corrupt-audio-payload");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> verifier.validateParseable(corruptMp3, "mp3"))
                .withMessageContaining("损坏或无法解析");
    }

    private static byte[] createMinimalPcmWav(int sampleRate, int sampleCount) {
        int channels = 1;
        int bitsPerSample = 16;
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;
        int dataSize = sampleCount * blockAlign;
        ByteBuffer buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        buf.put(new byte[]{'R', 'I', 'F', 'F'});
        buf.putInt(36 + dataSize);
        buf.put(new byte[]{'W', 'A', 'V', 'E'});
        buf.put(new byte[]{'f', 'm', 't', ' '});
        buf.putInt(16);
        buf.putShort((short) 1); // PCM
        buf.putShort((short) channels);
        buf.putInt(sampleRate);
        buf.putInt(byteRate);
        buf.putShort((short) blockAlign);
        buf.putShort((short) bitsPerSample);
        buf.put(new byte[]{'d', 'a', 't', 'a'});
        buf.putInt(dataSize);
        return buf.array();
    }
}
