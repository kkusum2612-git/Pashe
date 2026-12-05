package com.pashe.app.blood.matching;

import com.pashe.app.blood.request.BloodRequest;
import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DonorMatchingAlertServiceTest {
    private final DonorAlertRepository alerts = mock(DonorAlertRepository.class);
    private final BloodRequestRepository requests = mock(BloodRequestRepository.class);
    private final DonorMatchingService matching = mock(DonorMatchingService.class);
    private final DonorAlertService service = new DonorAlertService(alerts, requests, matching);
    private final UUID donor = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final OffsetDateTime now = OffsetDateTime.now();
    private final BloodRequest request = new BloodRequest(id, UUID.randomUUID(), "O+", 1, "Test Hospital",
            "URGENT", now.plusHours(2), 0, 0, "ACTIVE", now.minusMinutes(1), now, 23.8, 90.4, "Floor 3");

    private DonorAlertView view(String response) {
        return new DonorAlertView(id, "O+", 1, "Test Hospital", response.equals("ACCEPTED") ? "Floor 3" : null,
                response.equals("DECLINED") ? null : 23.8, response.equals("DECLINED") ? null : 90.4,
                "URGENT", request.expiresAt(), 1.5, now, response, response.equals("PENDING") ? null : now,
                "ACTIVE", response.equals("PENDING"));
    }

    private void pending() {
        when(alerts.findForDonor(donor, id)).thenReturn(Optional.of(view("PENDING")));
        when(requests.lockForMatchingResponse(id)).thenReturn(Optional.of(request));
        when(matching.needsMoreDonors(eq(request), any())).thenReturn(true);
    }

    @Test
    void returnsOnlyCurrentDonorsInbox() {
        when(alerts.findForDonor(donor)).thenReturn(List.of(view("PENDING")));
        assertEquals(List.of(view("PENDING")), service.inbox(donor));
        verifyNoInteractions(requests, matching);
    }

    @Test
    void acceptsAndIncrementsOnlyAcceptedCount() {
        pending();
        when(alerts.findForDonor(donor, id)).thenReturn(Optional.of(view("PENDING")),
                Optional.of(view("PENDING")), Optional.of(view("ACCEPTED")));
        when(matching.eligibleToAccept(eq(request), eq(donor), any())).thenReturn(true);
        when(requests.incrementAcceptedDonors(id)).thenReturn(true);
        when(alerts.respond(eq(donor), eq(id), eq("ACCEPTED"), any())).thenReturn(true);
        assertEquals("Floor 3", service.respond(donor, id, DonorAlertService.Response.ACCEPTED).hospitalAddress());
        verify(requests).incrementAcceptedDonors(id);
        verify(alerts).respond(eq(donor), eq(id), eq("ACCEPTED"), any());
    }

    @Test
    void declineDoesNotIncrementCountOrRevealAddress() {
        pending();
        when(alerts.findForDonor(donor, id)).thenReturn(Optional.of(view("PENDING")),
                Optional.of(view("PENDING")), Optional.of(view("DECLINED")));
        when(alerts.respond(eq(donor), eq(id), eq("DECLINED"), any())).thenReturn(true);
        assertNull(service.respond(donor, id, DonorAlertService.Response.DECLINED).hospitalAddress());
        verify(requests, never()).incrementAcceptedDonors(any());
        verify(matching, never()).eligibleToAccept(any(), any(), any());
    }

    @Test
    void repeatAcceptanceIsIdempotent() {
        when(alerts.findForDonor(donor, id)).thenReturn(Optional.of(view("ACCEPTED")));
        when(requests.lockForMatchingResponse(id)).thenReturn(Optional.of(request));
        assertEquals("ACCEPTED", service.respond(donor, id, DonorAlertService.Response.ACCEPTED).responseStatus());
        verify(requests, never()).incrementAcceptedDonors(any());
        verify(alerts, never()).respond(any(), any(), any(), any());
    }

    @Test
    void otherDonorsCannotRespond() {
        when(alerts.findForDonor(donor, id)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.respond(donor, id, DonorAlertService.Response.ACCEPTED)).getStatusCode());
        verifyNoInteractions(requests, matching);
    }

    @Test
    void fullOrExpiredRequestRejectsResponse() {
        pending();
        when(matching.needsMoreDonors(eq(request), any())).thenReturn(false);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.respond(donor, id, DonorAlertService.Response.ACCEPTED)).getStatusCode());
        verify(requests, never()).incrementAcceptedDonors(any());
        verify(alerts, never()).respond(any(), any(), any(), any());
    }

    @Test
    void donorMustStillBeEligible() {
        pending();
        when(matching.eligibleToAccept(eq(request), eq(donor), any())).thenReturn(false);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.respond(donor, id, DonorAlertService.Response.ACCEPTED)).getStatusCode());
        verify(requests, never()).incrementAcceptedDonors(any());
        verify(alerts, never()).respond(any(), any(), any(), any());
    }

    @Test
    void databaseCapacityGuardRejectsStaleAcceptance() {
        pending();
        when(matching.eligibleToAccept(eq(request), eq(donor), any())).thenReturn(true);
        when(requests.incrementAcceptedDonors(id)).thenReturn(false);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.respond(donor, id, DonorAlertService.Response.ACCEPTED)).getStatusCode());
        verify(alerts, never()).respond(any(), any(), any(), any());
    }

    @Test
    void cannotReverseAnAnsweredAlert() {
        when(alerts.findForDonor(donor, id)).thenReturn(Optional.of(view("DECLINED")));
        when(requests.lockForMatchingResponse(id)).thenReturn(Optional.of(request));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.respond(donor, id, DonorAlertService.Response.ACCEPTED)).getStatusCode());
        verifyNoInteractions(matching);
        verify(requests, never()).incrementAcceptedDonors(any());
    }
}
