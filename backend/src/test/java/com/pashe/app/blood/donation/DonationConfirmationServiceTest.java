package com.pashe.app.blood.donation;

import com.pashe.app.blood.donor.DonorProfile;
import com.pashe.app.blood.donor.DonorProfileRepository;
import com.pashe.app.blood.matching.BloodMatchingPolicy;
import com.pashe.app.blood.matching.DonorAlertRepository;
import com.pashe.app.blood.matching.DonorAlertView;
import com.pashe.app.blood.matching.DonorMatchingService;
import com.pashe.app.blood.request.BloodRequest;
import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DonationConfirmationServiceTest {
    private final DonationRecordRepository records = mock(DonationRecordRepository.class);
    private final DonorAlertRepository alerts = mock(DonorAlertRepository.class);
    private final BloodRequestRepository requests = mock(BloodRequestRepository.class);
    private final DonorProfileRepository donors = mock(DonorProfileRepository.class);
    private final DonorMatchingService matching = mock(DonorMatchingService.class);
    private final DonationConfirmationService service = new DonationConfirmationService(records, alerts, requests, donors, matching);
    private final UUID requester = UUID.randomUUID(), donor = UUID.randomUUID(), requestId = UUID.randomUUID(), code = UUID.randomUUID(), id = UUID.randomUUID();
    private final OffsetDateTime now = OffsetDateTime.now();
    private final BloodRequest active = request("ACTIVE", 0, now.plusHours(2));
    private final BloodRequest fulfilled = request("FULFILLED", 1, now.plusHours(2));
    private final DonationRecord pending = new DonationRecord(id, requestId, donor, code, null, null, null, null, null);
    private final DonationRecord confirmed = new DonationRecord(id, requestId, donor, code, now, LocalDate.now(), "Test Donor", "O+", "Hospital");

    private BloodRequest request(String status, int units, OffsetDateTime deadline) {
        return new BloodRequest(requestId, requester, "O+", 1, "Hospital", "URGENT", deadline, 1, units, status, now.minusDays(1), now);
    }
    private DonorAlertView alert(String status) {
        return new DonorAlertView(requestId, "O+", 1, "Hospital", null, null, null, "URGENT", active.expiresAt(), 1, now, status, now, "ACTIVE", false);
    }
    private void owner(BloodRequest request) {
        when(requests.findByIdForRequester(requestId, requester)).thenReturn(Optional.of(request));
        when(requests.lockForMatchingResponse(requestId)).thenReturn(Optional.of(request));
    }
    private void ready() {
        owner(active);
        when(records.findForCode(requestId, code)).thenReturn(Optional.of(pending));
        when(alerts.findForDonor(donor, requestId)).thenReturn(Optional.of(alert("ACCEPTED")));
        when(donors.lockForMatchingResponse(donor)).thenReturn(Optional.of(new DonorProfile(donor, "O+", "Dhaka", null, true, now, now)));
        when(matching.policy()).thenReturn(BloodMatchingPolicy.fromSettings(120, true, "5,10", "Asia/Dhaka"));
    }
    @Test void issuesStableCodeForAcceptedDonor() {
        when(alerts.findForDonor(donor, requestId)).thenReturn(Optional.of(alert("ACCEPTED")));
        when(requests.lockForMatchingResponse(requestId)).thenReturn(Optional.of(active));
        when(records.issue(requestId, donor)).thenReturn(pending);
        assertEquals(code, service.issueCode(donor, requestId).code());
    }
    @Test void refusesCodeBeforeAcceptance() {
        when(alerts.findForDonor(donor, requestId)).thenReturn(Optional.of(alert("PENDING")));
        when(requests.lockForMatchingResponse(requestId)).thenReturn(Optional.of(active));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> service.issueCode(donor, requestId)).getStatusCode());
        verifyNoInteractions(records);
    }
    @Test void refusesAnotherRequestersConfirmation() {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class, () -> service.confirm(UUID.randomUUID(), requestId, code)).getStatusCode());
        verifyNoInteractions(records, donors);
        verify(requests, never()).lockForMatchingResponse(any());
    }
    @Test void refusesCodeForWrongRequest() {
        owner(active);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class, () -> service.confirm(requester, requestId, code)).getStatusCode());
        verify(requests, never()).incrementConfirmedUnits(any());
    }
    @Test void confirmsOneUnitAndUpdatesProfile() {
        ready();
        when(requests.findByIdForRequester(requestId, requester)).thenReturn(Optional.of(active), Optional.of(fulfilled));
        when(records.confirm(eq(id), eq(donor), any(), any(), eq("O+"), eq("Hospital"))).thenReturn(true);
        when(requests.incrementConfirmedUnits(requestId)).thenReturn(true);
        assertEquals(fulfilled, service.confirm(requester, requestId, code));
        verify(requests).incrementConfirmedUnits(requestId);
        verify(donors).recordConfirmedDonation(eq(donor), any(LocalDate.class));
    }
    @Test void repeatDoesNotIncrementEvenAfterFulfillment() {
        owner(fulfilled);
        when(records.findForCode(requestId, code)).thenReturn(Optional.of(confirmed));
        assertEquals(fulfilled, service.confirm(requester, requestId, code));
        verify(requests, never()).incrementConfirmedUnits(any());
        verifyNoInteractions(donors, alerts);
    }
    @Test void rejectsExpiredRequest() {
        ready();
        owner(request("ACTIVE", 0, now.minusMinutes(1)));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> service.confirm(requester, requestId, code)).getStatusCode());
        verify(records, never()).confirm(any(), any(), any(), any(), any(), any());
    }
    @Test void rejectsDonorWithRecentConfirmedDonation() {
        ready();
        when(records.latestConfirmedDate(donor)).thenReturn(Optional.of(LocalDate.now()));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class, () -> service.confirm(requester, requestId, code)).getStatusCode());
        verify(requests, never()).incrementConfirmedUnits(any());
    }
    @Test void historyUsesConfiguredCooldown() {
        LocalDate last = LocalDate.of(2026, 11, 1);
        when(donors.findByUserId(donor)).thenReturn(Optional.of(new DonorProfile(donor, "O+", "Dhaka", last, true, now, now)));
        when(matching.policy()).thenReturn(BloodMatchingPolicy.fromSettings(90, true, "5,10", "Asia/Dhaka"));
        when(records.history(donor)).thenReturn(List.of(confirmed));
        var history = service.history(donor);
        assertEquals(last.plusDays(90), history.nextEligibleDate());
        assertEquals(1, history.donations().size());
    }
    @Test void certificateRequiresConfirmedDonorOwnership() {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class, () -> service.certificateRecord(donor, id)).getStatusCode());
        when(records.confirmedForDonor(id, donor)).thenReturn(Optional.of(confirmed));
        assertEquals(confirmed, service.certificateRecord(donor, id));
    }
}
