package com.pashe.app.blood.matching;

import com.pashe.app.blood.request.BloodRequest;
import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DonorMatchingSearchServiceTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-06T03:00:00+06:00");
    private final BloodRequestRepository requests = mock(BloodRequestRepository.class);
    private final DonorMatchingService matching = mock(DonorMatchingService.class);
    private final DonorAlertRepository alerts = mock(DonorAlertRepository.class);
    private final DonorMatchingSearchService service = new DonorMatchingSearchService(requests, matching, alerts, 300);
    private final BloodRequest request = new BloodRequest(UUID.randomUUID(), UUID.randomUUID(), "A+", 2,
            "Test hospital", "URGENT", NOW.plusHours(2), 0, 0, "ACTIVE", NOW.minusMinutes(1), NOW,
            23.8, 90.4, null);
    private final DonorMatchingEngine.Match candidate = new DonorMatchingEngine.Match(UUID.randomUUID(), 1.5);

    private void due(int stage) {
        when(requests.lockDueMatchingRequest(request.id(), NOW))
                .thenReturn(Optional.of(new BloodRequestRepository.MatchingWork(request, stage)));
        when(matching.needsMoreDonors(request, NOW)).thenReturn(true);
        when(matching.policy()).thenReturn(BloodMatchingPolicy.fromSettings(120, true, "5,10,20,50", "Asia/Dhaka"));
    }

    @Test
    void firstSearchPersistsAlertAndSchedulesExpansion() {
        due(0);
        when(matching.findMatches(request, 0, NOW)).thenReturn(List.of(candidate));
        when(alerts.insertIfAbsent(request.id(), candidate, NOW)).thenReturn(true);
        assertEquals(1, service.searchDueRequest(request.id(), NOW));
        verify(requests).scheduleNextMatchingSearch(request.id(), 1, NOW.plusSeconds(300));
    }

    @Test
    void duplicateAlertDoesNotCountAsNewAndSearchStillAdvances() {
        due(1);
        when(matching.findMatches(request, 1, NOW)).thenReturn(List.of(candidate));
        when(alerts.insertIfAbsent(request.id(), candidate, NOW)).thenReturn(false);
        assertEquals(0, service.searchDueRequest(request.id(), NOW));
        verify(requests).scheduleNextMatchingSearch(request.id(), 2, NOW.plusSeconds(300));
    }

    @Test
    void emptySearchAtMaximumRadiusRepeatsMaximum() {
        due(3);
        when(matching.findMatches(request, 3, NOW)).thenReturn(List.of());
        assertEquals(0, service.searchDueRequest(request.id(), NOW));
        verify(requests).scheduleNextMatchingSearch(request.id(), 3, NOW.plusSeconds(300));
        verifyNoInteractions(alerts);
    }

    @Test
    void noDueWorkDoesNotSearchOrAlert() {
        when(requests.lockDueMatchingRequest(request.id(), NOW)).thenReturn(Optional.empty());
        assertEquals(0, service.searchDueRequest(request.id(), NOW));
        verifyNoInteractions(matching, alerts);
    }

    @Test
    void sufficientDonorsDoesNotSearchOrAdvance() {
        due(0);
        when(matching.needsMoreDonors(request, NOW)).thenReturn(false);
        assertEquals(0, service.searchDueRequest(request.id(), NOW));
        verifyNoInteractions(alerts);
        verify(requests, never()).scheduleNextMatchingSearch(any(), anyInt(), any());
    }

    @Test
    void alertErrorPreventsAdvance() {
        due(0);
        when(matching.findMatches(request, 0, NOW)).thenReturn(List.of(candidate));
        when(alerts.insertIfAbsent(request.id(), candidate, NOW)).thenThrow(new IllegalStateException("test"));
        assertThrows(IllegalStateException.class, () -> service.searchDueRequest(request.id(), NOW));
        verify(requests, never()).scheduleNextMatchingSearch(any(), anyInt(), any());
    }

    @Test
    void clampsOldStageWhenPolicyChanges() {
        due(9);
        when(matching.findMatches(request, 3, NOW)).thenReturn(List.of());
        assertEquals(0, service.searchDueRequest(request.id(), NOW));
        verify(requests).scheduleNextMatchingSearch(request.id(), 3, NOW.plusSeconds(300));
    }
}
