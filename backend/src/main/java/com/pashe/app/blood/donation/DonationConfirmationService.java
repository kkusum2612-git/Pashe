package com.pashe.app.blood.donation;

import com.pashe.app.blood.donor.DonorProfileRepository;
import com.pashe.app.blood.matching.DonorAlertRepository;
import com.pashe.app.blood.matching.DonorMatchingService;
import com.pashe.app.blood.request.BloodRequest;
import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DonationConfirmationService {
    private final DonationRecordRepository records;
    private final DonorAlertRepository alerts;
    private final BloodRequestRepository requests;
    private final DonorProfileRepository donors;
    private final DonorMatchingService matching;

    public DonationConfirmationService(DonationRecordRepository records, DonorAlertRepository alerts,
            BloodRequestRepository requests, DonorProfileRepository donors, DonorMatchingService matching) {
        this.records = records; this.alerts = alerts; this.requests = requests;
        this.donors = donors; this.matching = matching;
    }

    public record Code(UUID code) {}
    public record History(List<DonationRecordView> donations, LocalDate lastDonationDate,
            LocalDate nextEligibleDate, int cooldownDays, boolean hasProfile) {}

    @Transactional
    public Code issueCode(UUID donorId, UUID requestId) {
        // Verify ownership before locking; request lock matches F3's lock order.
        alerts.findForDonor(donorId, requestId).orElseThrow(DonationConfirmationService::notFound);
        var request = requests.lockForMatchingResponse(requestId).orElseThrow(DonationConfirmationService::notFound);
        var alert = alerts.findForDonor(donorId, requestId).orElseThrow(DonationConfirmationService::notFound);
        if (!"ACCEPTED".equals(alert.responseStatus())) throw conflict("Accept the request first");
        requireActive(request, OffsetDateTime.now());
        var record = records.issue(requestId, donorId);
        if (record.confirmed()) throw conflict("Donation already confirmed");
        return new Code(record.confirmationCode());
    }

    @Transactional
    public BloodRequest confirm(UUID requesterId, UUID requestId, UUID code) {
        requests.findByIdForRequester(requestId, requesterId).orElseThrow(DonationConfirmationService::notFound);
        var request = requests.lockForMatchingResponse(requestId).orElseThrow(DonationConfirmationService::notFound);
        if (!request.requesterUserId().equals(requesterId)) throw notFound();
        var record = records.findForCode(requestId, code).orElseThrow(DonationConfirmationService::notFound);
        // Same code remains idempotent even after fulfillment or expiry.
        if (record.confirmed()) return request;
        var alert = alerts.findForDonor(record.donorUserId(), requestId).orElseThrow(DonationConfirmationService::notFound);
        if (!"ACCEPTED".equals(alert.responseStatus())) throw conflict("Donor has not accepted");
        // Serialize confirmations for the same donor across different requests.
        var donor = donors.lockForMatchingResponse(record.donorUserId()).orElseThrow(DonationConfirmationService::notFound);
        if ("UNKNOWN".equals(donor.bloodGroup())) throw conflict("Confirm donor blood group in My Profile first");
        OffsetDateTime now = OffsetDateTime.now();
        requireActive(request, now);
        LocalDate date = now.atZoneSameInstant(matching.policy().donationDateZone()).toLocalDate();
        LocalDate cutoff = date.minusDays(matching.policy().cooldownDays());
        // Self-reported date may already describe this donation; confirmed history is authoritative here.
        if (records.latestConfirmedDate(record.donorUserId()).filter(last -> last.isAfter(cutoff)).isPresent()) {
            throw conflict("Donor has a recent confirmed donation");
        }
        if (!records.confirm(record.id(), record.donorUserId(), now, date, donor.bloodGroup(), request.hospitalName())) {
            throw conflict("Donation could not be confirmed");
        }
        if (!requests.incrementConfirmedUnits(requestId)) throw conflict("Request is full or expired");
        donors.recordConfirmedDonation(record.donorUserId(), date);
        return requests.findByIdForRequester(requestId, requesterId).orElseThrow(DonationConfirmationService::notFound);
    }

    @Transactional(readOnly = true)
    public History history(UUID donorId) {
        var profile = donors.findByUserId(donorId);
        LocalDate last = profile.map(p -> p.lastDonationDate()).orElse(null);
        int cooldown = matching.policy().cooldownDays();
        return new History(records.history(donorId).stream().map(DonationRecord::view).toList(), last,
                last == null ? null : last.plusDays(cooldown), cooldown, profile.isPresent());
    }

    @Transactional(readOnly = true)
    public DonationRecord certificateRecord(UUID donorId, UUID donationId) {
        return records.confirmedForDonor(donationId, donorId).orElseThrow(DonationConfirmationService::notFound);
    }

    private static void requireActive(BloodRequest request, OffsetDateTime now) {
        if (!"ACTIVE".equals(request.status()) || !request.expiresAt().isAfter(now)
                || request.confirmedUnits() >= request.requiredUnits()) throw conflict("Request is full or expired");
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Donation or request not found");
    }
    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
