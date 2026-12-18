package com.pashe.app.blood.donation;

import com.pashe.app.blood.request.BloodRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/blood")
public class DonationConfirmationController {
    private final DonationConfirmationService service;
    private final DonationCertificateService certificates;
    public DonationConfirmationController(DonationConfirmationService service, DonationCertificateService certificates) {
        this.service = service; this.certificates = certificates;
    }
    public record ConfirmationRequest(@NotNull UUID code) {}

    @PostMapping("/donor-alerts/{requestId}/donation-code")
    public ResponseEntity<DonationConfirmationService.Code> code(Principal principal, @PathVariable UUID requestId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.issueCode(UUID.fromString(principal.getName()), requestId));
    }

    @PostMapping("/requests/{requestId}/confirm-donation")
    public BloodRequest confirm(Principal principal, @PathVariable UUID requestId,
            @Valid @RequestBody ConfirmationRequest body) {
        return service.confirm(UUID.fromString(principal.getName()), requestId, body.code());
    }

    @GetMapping("/donations")
    public ResponseEntity<DonationConfirmationService.History> history(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.history(UUID.fromString(principal.getName())));
    }

    @GetMapping("/donations/{donationId}/certificate")
    public ResponseEntity<byte[]> certificate(Principal principal, @PathVariable UUID donationId) {
        byte[] pdf = certificates.create(service.certificateRecord(UUID.fromString(principal.getName()), donationId));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"pashe-donation-" + donationId + ".pdf\"")
                .body(pdf);
    }
}
