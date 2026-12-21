package com.pashe.app.healthpassport;

import java.util.UUID;
import com.pashe.app.blood.donor.DonorProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class HealthPassportService {
    private final HealthPassportRepository repository;
    private final HealthPassportTokenService tokens;
    private final DonorProfileRepository donors;

    public HealthPassportService(HealthPassportRepository repository, HealthPassportTokenService tokens,
            DonorProfileRepository donors) {
        this.repository = repository;
        this.tokens = tokens;
        this.donors = donors;
    }

    public record IssuedToken(String token) {}

    @Transactional(readOnly = true)
    public HealthPassportOwnerView get(UUID userId) {
        var stored = repository.findOwner(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Health Passport not found"));
        String token = tokens.recover(userId, stored.encryptedToken());
        if (token != null && !tokens.hash(token).equals(stored.tokenHash())) token = null;
        return new HealthPassportOwnerView(stored.passport(), stored.tokenHash() != null, token);
    }

    @Transactional
    public HealthPassportOwnerView save(UUID userId, HealthPassportRequest request) {
        repository.lockUser(userId);
        repository.save(userId, request);
        donors.syncBloodGroup(userId, request.bloodGroup());
        return get(userId);
    }

    @Transactional
    public IssuedToken issue(UUID userId) {
        if (!repository.lockPassport(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Save your Health Passport first");
        }
        String token = tokens.generate();
        repository.replaceToken(userId, tokens.hash(token), tokens.encrypt(userId, token));
        return new IssuedToken(token);
    }

    @Transactional
    public void revoke(UUID userId) {
        if (repository.lockPassport(userId)) repository.revokeToken(userId);
    }

    @Transactional(readOnly = true)
    public HealthPassport emergency(String token) {
        if (!tokens.isValidFormat(token)) throw unavailable();
        return repository.findEmergency(tokens.hash(token)).orElseThrow(HealthPassportService::unavailable);
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Emergency passport unavailable");
    }
}
