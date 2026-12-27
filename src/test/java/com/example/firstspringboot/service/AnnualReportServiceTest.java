package com.example.firstspringboot.service;

import com.example.firstspringboot.mapper.AnnualReportMapper;
import com.example.firstspringboot.vo.AnnualListeningRow;
import com.example.firstspringboot.vo.AnnualReport;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnnualReportServiceTest {
    private final AnnualListeningService listening = mock(AnnualListeningService.class);
    private final AnnualReportMapper reports = mock(AnnualReportMapper.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final AnnualReportService service = new AnnualReportService(listening, reports, json);

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(42L, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void snapshotRoundTripsIncludingDateKeysAndShortListensAndRebuildReplacesIt() {
        var day = LocalDate.of(2024, 2, 29);
        var stats = AnnualListeningService.aggregate(2024, List.of(
                new AnnualListeningRow(day, 1, 7L, "A", "B", null, 5L, 0L, 5L, 0L, day.atTime(1, 30))));
        when(listening.statistics(2024)).thenReturn(stats, AnnualListeningService.aggregate(2024, List.of()));
        var first = service.report(2024, false);
        assertThat(first.empty()).isFalse();
        assertThat(first.mode()).isEqualTo(AnnualReport.Mode.SNAPSHOT);
        var saved = ArgumentCaptor.forClass(String.class);
        verify(reports).save(eq(42L), eq(2024), eq(2), saved.capture());
        when(reports.find(42L, 2024, 2)).thenReturn(saved.getValue());
        assertThat(service.report(2024, false)).isEqualTo(first);
        verify(listening).statistics(2024);
        assertThat(service.report(2024, true).empty()).isTrue();
        verify(reports, times(2)).save(eq(42L), eq(2024), eq(2), anyString());
    }

    @Test
    void anotherRequestMayHaveGeneratedTheSnapshotWhileWaitingForLock() throws Exception {
        var empty = new AnnualReport(2024, 2, AnnualReport.Mode.SNAPSHOT,
                LocalDateTime.of(2025, 2, 1, 0, 0), true, AnnualListeningService.aggregate(2024, List.of()));
        when(reports.lock(42L, 2024, 2)).thenReturn(json.writeValueAsString(empty));
        assertThat(service.report(2024, false)).isEqualTo(empty);
        verifyNoInteractions(listening);
        verify(reports, never()).save(anyLong(), anyInt(), anyInt(), anyString());
    }

    @Test
    void incompleteSnapshotIsRegeneratedAndFailureCanBeRetried() {
        when(reports.find(42L, 2024, 2)).thenReturn("{}");
        when(reports.lock(42L, 2024, 2)).thenReturn("{}");
        when(listening.statistics(2024)).thenThrow(new IllegalStateException("failed"))
                .thenReturn(AnnualListeningService.aggregate(2024, List.of()));
        assertThatThrownBy(() -> service.report(2024, false)).isInstanceOf(IllegalStateException.class);
        verify(reports, never()).save(anyLong(), anyInt(), anyInt(), anyString());
        assertThat(service.report(2024, false).empty()).isTrue();
        verify(reports).save(eq(42L), eq(2024), eq(2), anyString());
    }

    @Test
    void refreshesDuringLateArrivalWindowThenFreezesAfterFinalRefresh() {
        var start = LocalDateTime.of(2025, 1, 1, 0, 0);
        var cutoff = start.plusDays(8);
        assertThat(AnnualReportService.expired(2024, start, start.plusMinutes(59))).isFalse();
        assertThat(AnnualReportService.expired(2024, start, start.plusHours(1))).isTrue();
        assertThat(AnnualReportService.expired(2024, cutoff.minusSeconds(1), cutoff)).isTrue();
        assertThat(AnnualReportService.expired(2024, cutoff, cutoff.plusYears(1))).isFalse();
    }
}
