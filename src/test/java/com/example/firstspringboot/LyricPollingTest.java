package com.example.firstspringboot;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.dto.AudioVersionDTO;
import com.example.firstspringboot.dto.LyricWorkerRequestDTO;
import com.example.firstspringboot.dto.LyricWorkerResultDTO;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.service.impl.LyricGenerationServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LyricPollingTest {
    private static final long START = 1_000;
    private final AtomicLong now = new AtomicLong(START);
    private final LyricProperties properties = new LyricProperties();
    private final SongLyricJobMapper mapper = mock(SongLyricJobMapper.class);
    private final LyricGenerationServiceImpl generation = new LyricGenerationServiceImpl();

    @BeforeEach
    void setUp() {
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenAnswer(ignored -> now.get());
        ReflectionTestUtils.setField(generation, "clock", clock);
        ReflectionTestUtils.setField(generation, "songLyricJobMapper", mapper);
        ReflectionTestUtils.setField(generation, "lyricProperties", properties);
    }

    @Test
    void workerJsonPreservesRequestAndResultFields() throws Exception {
        ObjectMapper json = new ObjectMapper();
        LyricWorkerRequestDTO request = new LyricWorkerRequestDTO("song.mp3", "ref", "text", "small");
        assertEquals(json.readTree("""
                {"audio":"song.mp3","reference":"ref","embedded":"text","model":"small"}
                """), json.valueToTree(request));

        LyricWorkerResultDTO result = json.readValue("""
                {"verified":true,"lrc":"[00:01]line"}
                """, LyricWorkerResultDTO.class);
        assertEquals(new LyricWorkerResultDTO(true, "[00:01]line"), result);
    }

    @Test
    void emptyQueueWaitsForConfiguredIdleDelay() {
        properties.getGeneration().setIdlePollDelayMs(6_000);

        generation.pollForJobs();
        now.addAndGet(2_000);
        generation.pollForJobs();
        now.addAndGet(2_000);
        generation.pollForJobs();
        verify(mapper, times(1)).next(anyLong());

        now.addAndGet(2_000);
        generation.pollForJobs();
        verify(mapper).next(START + 6_000);
    }

    @Test
    void enqueueDuringAnEmptyQueryWakesTheNextTick() {
        AudioVersionDTO audio = new AudioVersionDTO(Path.of("song.mp3"), "version");
        when(mapper.next(START)).thenAnswer(ignored -> {
            generation.findOrEnqueue(7L, audio, "", false);
            return null;
        });

        generation.pollForJobs();
        now.addAndGet(2_000);
        generation.pollForJobs();

        verify(mapper).enqueue(7L, "version");
        verify(mapper).next(START + 2_000);
    }

    @Test
    void findingATaskKeepsTheQueueOnTheRegularCadence() {
        SongLyricJob job = new SongLyricJob();
        job.setId(7L);
        when(mapper.next(START)).thenReturn(job);

        generation.pollForJobs();
        now.addAndGet(2_000);
        generation.pollForJobs();

        verify(mapper).next(START + 2_000);
    }

    @Test
    void disabledGenerationDoesNotQueryTheQueue() {
        properties.getGeneration().setEnabled(false);

        generation.pollForJobs();
        generation.processNext();

        verifyNoInteractions(mapper);
    }

    @Test
    void rabbitModeDisablesV1PollingAndLooksUpOnlyDispatchedJob() {
        properties.getGeneration().getRabbit().setEnabled(true);
        generation.pollForJobs();
        verifyNoInteractions(mapper);

        generation.processDispatchedJob(7L);
        verify(mapper).findById(7L);
    }
}
