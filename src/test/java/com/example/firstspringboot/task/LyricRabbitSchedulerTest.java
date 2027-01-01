package com.example.firstspringboot.task;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.dto.LyricJobDispatchDTO;
import com.example.firstspringboot.mapper.LyricJobOutboxMapper;
import com.example.firstspringboot.service.LyricGenerationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LyricRabbitSchedulerTest {
    private final LyricJobOutboxMapper outbox = mock(LyricJobOutboxMapper.class);
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final LyricGenerationService generation = mock(LyricGenerationService.class);
    private final LyricRabbitScheduler scheduler =
            new LyricRabbitScheduler(outbox, rabbit, new LyricProperties(), generation, java.time.Clock.systemUTC());

    @Test
    void publishesOnlyAfterWinningReservationAndDelaysRecheckOnConfirm() {
        arrangeDueJobs(new LyricJobDispatchDTO(1, 0), new LyricJobDispatchDTO(2, 0));
        when(outbox.postpone(eq(2L), eq(0L), anyLong())).thenReturn(1);
        acknowledge(true, "2");

        scheduler.publishDue();

        verify(rabbit).convertAndSend(eq(""), eq("music.lyric.jobs"), eq("2"),
                any(MessagePostProcessor.class), any(CorrelationData.class));
        ArgumentCaptor<Long> previous = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Long> next = ArgumentCaptor.forClass(Long.class);
        verify(outbox, times(2)).postpone(eq(2L), previous.capture(), next.capture());
        assertEquals(List.of(0L, next.getAllValues().get(0)), previous.getAllValues());
        assertTrue(next.getValue() - previous.getValue() > 250_000);
    }

    @Test
    void releasesReservationToShortRetryOnBrokerNack() {
        arrangeDueJobs(new LyricJobDispatchDTO(1, 0));
        when(outbox.postpone(eq(1L), eq(0L), anyLong())).thenReturn(1);
        acknowledge(false, "1");

        scheduler.publishDue();

        ArgumentCaptor<Long> previous = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Long> next = ArgumentCaptor.forClass(Long.class);
        verify(outbox, times(2)).postpone(eq(1L), previous.capture(), next.capture());
        assertEquals(List.of(0L, next.getAllValues().get(0)), previous.getAllValues());
        assertTrue(next.getValue() < previous.getValue());
    }

    @Test
    void interruptionStopsDispatchWithoutChangingReservation() {
        arrangeDueJobs(new LyricJobDispatchDTO(1, 0), new LyricJobDispatchDTO(2, 0));
        when(outbox.postpone(eq(1L), eq(0L), anyLong())).thenReturn(1);
        doAnswer(call -> {
            Thread.currentThread().interrupt();
            return null;
        }).when(rabbit).convertAndSend(eq(""), eq("music.lyric.jobs"), eq("1"),
                any(MessagePostProcessor.class), any(CorrelationData.class));

        try {
            scheduler.publishDue();
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        verify(outbox, times(1)).postpone(anyLong(), anyLong(), anyLong());
    }

    @Test
    void rejectsMalformedMessagesAndDelegatesPositiveJobId() {
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> scheduler.consume("garbage"));
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> scheduler.consume("0"));
        verifyNoInteractions(generation);

        scheduler.consume("42");
        verify(generation).processDispatchedJob(42L);
    }

    private void arrangeDueJobs(LyricJobDispatchDTO... dispatches) {
        when(outbox.due(anyLong(), anyInt())).thenReturn(List.of(dispatches));
    }

    private void acknowledge(boolean accepted, String payload) {
        doAnswer(call -> {
            CorrelationData correlation = call.getArgument(4);
            correlation.getFuture().complete(new CorrelationData.Confirm(accepted, null));
            return null;
        }).when(rabbit).convertAndSend(eq(""), eq("music.lyric.jobs"), eq(payload),
                any(MessagePostProcessor.class), any(CorrelationData.class));
    }
}
