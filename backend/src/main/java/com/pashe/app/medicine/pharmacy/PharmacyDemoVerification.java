
package com.pashe.app.medicine.pharmacy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.UUID;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/medicine/pharmacies/application/demo-phone")
class PharmacyDemoVerificationController {
    private final PharmacyDemoVerification service;

    PharmacyDemoVerificationController(PharmacyDemoVerification service) {
        this.service = service;
    }

    record Code(String demoCode) {}
    record Answer(@NotNull @Pattern(regexp = "[0-9]{6}") String code) {}

    @GetMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void available() {}

    @PostMapping
    Code send(Principal principal) {
        return new Code(service.issue(UUID.fromString(principal.getName())));
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(Principal principal, @Valid @RequestBody Answer request) {
        service.confirm(UUID.fromString(principal.getName()), request.code());
    }
}

@Service
@Profile("dev")
class PharmacyDemoVerification {
    private final PharmacyApplicationRepository applications;
    private final JdbcTemplate db;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    PharmacyDemoVerification(PharmacyApplicationRepository applications, JdbcTemplate db,
                             PasswordEncoder passwordEncoder, Clock clock) {
        this.applications = applications;
        this.db = db;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    record Challenge(String phone, String hash, OffsetDateTime expiry, int attempts) {}

    @Transactional
    public String issue(UUID owner) {
        var profile = lock(owner);
        var now = clock.instant().atOffset(ZoneOffset.UTC);
        var challenge = pending(profile.id());
        if (challenge != null && profile.phone().equals(challenge.phone())
                && challenge.expiry().minusMinutes(9).isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        }
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        db.update("""
            INSERT INTO medicine_pharmacy_demo_codes (pharmacy_id, phone, code_hash, expires_at)
            VALUES (?, ?, ?, ?) ON CONFLICT (pharmacy_id) DO UPDATE SET phone = EXCLUDED.phone,
                code_hash = EXCLUDED.code_hash, expires_at = EXCLUDED.expires_at, attempts = 0
            """, profile.id(), profile.phone(), passwordEncoder.encode(code), now.plusMinutes(10));
        return code;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void confirm(UUID owner, String answer) {
        var profile = lock(owner);
        var challenge = pending(profile.id());
        var now = clock.instant().atOffset(ZoneOffset.UTC);
        if (challenge == null || !profile.phone().equals(challenge.phone()) || !challenge.expiry().isAfter(now)
                || challenge.attempts() >= 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request a new demo code");
        }
        if (!passwordEncoder.matches(answer, challenge.hash())) {
            db.update("UPDATE medicine_pharmacy_demo_codes SET attempts = attempts + 1 WHERE pharmacy_id = ?",
                profile.id());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incorrect demo code");
        }
        db.update("""
            UPDATE medicine_pharmacies SET phone_verified_at = ?, phone_verification_mode = 'DEMO' WHERE id = ?
            """, now, profile.id());
        db.update("DELETE FROM medicine_pharmacy_demo_codes WHERE pharmacy_id = ?", profile.id());
    }

    private Challenge pending(UUID id) {
        return db.query("""
            SELECT phone, code_hash, expires_at, attempts FROM medicine_pharmacy_demo_codes WHERE pharmacy_id = ?
            """, (rs, row) -> new Challenge(rs.getString(1), rs.getString(2),
            rs.getObject(3, OffsetDateTime.class), rs.getInt(4)), id).stream().findFirst().orElse(null);
    }

    private PharmacyApplicationDtos.View lock(UUID owner) {
        var profile = applications.findMine(owner).flatMap(shop -> applications.findLocked(shop.id()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (profile.status() == PharmacyApplicationDtos.Status.SUSPENDED || profile.phoneVerified()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        return profile;
    }
}
