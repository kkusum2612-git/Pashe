package com.pashe.app.blood.contact;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/blood")
public class BloodContactController {
    private final BloodContactService service;

    public BloodContactController(BloodContactService service) { this.service = service; }

    public record Consent(@NotNull Boolean enabled) {}

    @GetMapping("/requests/{requestId}/contacts")
    public ResponseEntity<BloodContactView> requester(Principal principal, @PathVariable UUID requestId) {
        return privateResponse(service.requester(userId(principal), requestId));
    }

    @PutMapping("/requests/{requestId}/contacts")
    public ResponseEntity<BloodContactView> requesterConsent(Principal principal, @PathVariable UUID requestId,
            @Valid @RequestBody Consent consent) {
        return privateResponse(service.setRequester(userId(principal), requestId, consent.enabled()));
    }

    @GetMapping("/donor-alerts/{requestId}/contacts")
    public ResponseEntity<BloodContactView> donor(Principal principal, @PathVariable UUID requestId) {
        return privateResponse(service.donor(userId(principal), requestId));
    }

    @PutMapping("/donor-alerts/{requestId}/contacts")
    public ResponseEntity<BloodContactView> donorConsent(Principal principal, @PathVariable UUID requestId,
            @Valid @RequestBody Consent consent) {
        return privateResponse(service.setDonor(userId(principal), requestId, consent.enabled()));
    }

    private static UUID userId(Principal principal) { return UUID.fromString(principal.getName()); }

    private static ResponseEntity<BloodContactView> privateResponse(BloodContactView view) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view);
    }
}
