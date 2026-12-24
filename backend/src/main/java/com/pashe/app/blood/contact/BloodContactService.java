package com.pashe.app.blood.contact;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BloodContactService {
    private final BloodContactRepository repository;

    public BloodContactService(BloodContactRepository repository) { this.repository = repository; }

    public BloodContactView requester(UUID userId, UUID requestId) {
        return repository.forRequester(userId, requestId).orElseThrow(BloodContactService::unavailable);
    }

    public BloodContactView donor(UUID userId, UUID requestId) {
        return repository.forDonor(userId, requestId).orElseThrow(BloodContactService::unavailable);
    }

    @Transactional
    public BloodContactView setRequester(UUID userId, UUID requestId, boolean enabled) {
        if (!repository.setRequesterConsent(userId, requestId, enabled)) throw unavailable();
        return requester(userId, requestId);
    }

    @Transactional
    public BloodContactView setDonor(UUID userId, UUID requestId, boolean enabled) {
        if (!repository.setDonorConsent(userId, requestId, enabled)) throw unavailable();
        return donor(userId, requestId);
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Contact sharing unavailable");
    }
}
