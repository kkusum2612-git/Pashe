package com.pashe.app.blood.matching;

import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DonorAlertService {
    public enum Response { ACCEPTED, DECLINED }
    private final DonorAlertRepository alerts;
    private final BloodRequestRepository requests;
    private final DonorMatchingService matching;

    public DonorAlertService(DonorAlertRepository alerts, BloodRequestRepository requests,
            DonorMatchingService matching) {
        this.alerts = alerts;
        this.requests = requests;
        this.matching = matching;
    }

    public List<DonorAlertView> inbox(UUID donorId) {
        return alerts.findForDonor(donorId);
    }

    private DonorAlertView ownedAlert(UUID donorId, UUID requestId) {
        return alerts.findForDonor(donorId, requestId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Donor alert not found"));
    }

    @Transactional
    public DonorAlertView respond(UUID donorId, UUID requestId, Response response) {
        // Check ownership before locking another feature's request row.
        ownedAlert(donorId, requestId);
        var request = requests.lockForMatchingResponse(requestId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Donor alert not found"));
        var alert = ownedAlert(donorId, requestId);
        String target = response.name();
        // Retries are safe, even after the request has closed.
        if (target.equals(alert.responseStatus())) return alert;
        if (!"PENDING".equals(alert.responseStatus())) throw conflict("Alert already answered");
        OffsetDateTime now = OffsetDateTime.now();
        if (!matching.needsMoreDonors(request, now)) throw conflict("Blood request is no longer accepting donors");
        if (response == Response.ACCEPTED) {
            if (!matching.eligibleToAccept(request, donorId, now)) throw conflict("Donor is no longer eligible");
            if (!requests.incrementAcceptedDonors(requestId)) throw conflict("Blood request is no longer accepting donors");
        }
        if (!alerts.respond(donorId, requestId, target, OffsetDateTime.now())) throw conflict("Alert already answered");
        return ownedAlert(donorId, requestId);
    }

    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }
}
