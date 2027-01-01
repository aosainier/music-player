package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.mapper.AnnualListeningMapper;
import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.mapper.AnnualReportMapper;
import com.example.firstspringboot.dto.AnnualListeningRowDTO;
import com.example.firstspringboot.vo.AnnualReportSnapshotVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
    private final AnnualListeningMapper listening = mock(AnnualListeningMapper.class);
    private final AnnualReportMapper reports = mock(AnnualReportMapper.class);
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final UserListeningService service = new UserListeningServiceImpl(null, listening, reports, json, null);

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
        var rows = List.of(
                new AnnualListeningRowDTO(day, 1, 7L, "A", "B", null, 5L, 0L, 5L, 0L, day.atTime(1, 30)));
        when(listening.selectDaily(eq(42L), any(), any())).thenReturn(rows).thenReturn(List.of());
        var first = service.annualReport(2024, false);
        assertThat(first.isEmpty()).isFalse();
        assertThat(first.getMode()).isEqualTo(AnnualReportSnapshotVO.Mode.SNAPSHOT);
        var saved = ArgumentCaptor.forClass(String.class);
        verify(reports).save(eq(42L), eq(2024), eq(2), saved.capture());
        when(reports.find(42L, 2024, 2)).thenReturn(saved.getValue());
        assertThat(service.annualReport(2024, false)).isEqualTo(first);
        verify(listening).selectDaily(eq(42L), any(), any());
        assertThat(service.annualReport(2024, true).isEmpty()).isTrue();
        verify(reports, times(2)).save(eq(42L), eq(2024), eq(2), anyString());
    }

    @Test
    void anotherRequestMayHaveGeneratedTheSnapshotWhileWaitingForLock() throws Exception {
        var empty = new AnnualReportSnapshotVO(2024, 2, AnnualReportSnapshotVO.Mode.SNAPSHOT,
                LocalDateTime.of(2025, 2, 1, 0, 0), true, UserListeningServiceImpl.aggregate(2024, List.of()));
        when(reports.lock(42L, 2024, 2)).thenReturn(json.writeValueAsString(empty));
        assertThat(service.annualReport(2024, false)).isEqualTo(empty);
        verifyNoInteractions(listening);
        verify(reports, never()).save(anyLong(), anyInt(), anyInt(), anyString());
    }

    @Test
    void incompleteSnapshotIsRegeneratedAndFailureCanBeRetried() throws Exception {
        var stats = UserListeningServiceImpl.aggregate(2024, List.of());
        var snapshot = new AnnualReportSnapshotVO(2024, 2, AnnualReportSnapshotVO.Mode.SNAPSHOT,
                LocalDateTime.of(2025, 2, 1, 0, 0), true, stats);
        var incomplete = json.valueToTree(snapshot);
        ((ObjectNode) incomplete.get("stats")).remove("repeatPlayCount");
        String incompleteJson = json.writeValueAsString(incomplete);
        when(reports.find(42L, 2024, 2)).thenReturn(incompleteJson);
        when(reports.lock(42L, 2024, 2)).thenReturn(incompleteJson);
        when(listening.selectDaily(eq(42L), any(), any())).thenThrow(new IllegalStateException("failed"))
                .thenReturn(List.of());
        assertThatThrownBy(() -> service.annualReport(2024, false)).isInstanceOf(IllegalStateException.class);
        verify(reports, never()).save(anyLong(), anyInt(), anyInt(), anyString());
        assertThat(service.annualReport(2024, false).isEmpty()).isTrue();
        verify(reports).save(eq(42L), eq(2024), eq(2), anyString());
    }

    @Test
    void refreshesDuringLateArrivalWindowThenFreezesAfterFinalRefresh() {
        var start = LocalDateTime.of(2025, 1, 1, 0, 0);
        var cutoff = start.plusDays(8);
        assertThat(UserListeningServiceImpl.expired(2024, start, start.plusMinutes(59))).isFalse();
        assertThat(UserListeningServiceImpl.expired(2024, start, start.plusHours(1))).isTrue();
        assertThat(UserListeningServiceImpl.expired(2024, cutoff.minusSeconds(1), cutoff)).isTrue();
        assertThat(UserListeningServiceImpl.expired(2024, cutoff, cutoff.plusYears(1))).isFalse();
    }
}
