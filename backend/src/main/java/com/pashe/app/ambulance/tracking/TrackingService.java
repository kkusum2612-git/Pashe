package com.pashe.app.ambulance.tracking;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class TrackingService {
    private final TrackingRepository repository;
    private final SecureRandom random = new SecureRandom();

    TrackingService(TrackingRepository repository) {
        this.repository = repository;
    }

    record Link(String token) {}
    record Live(String status, Double latitude, Double longitude, Instant updated, Integer minutes) {}

    List<TrackingRepository.Trip> trips(UUID user) {
        return repository.trips(user);
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(HexFormat.of().parseHex(token)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void require(boolean allowed) {
        if (!allowed) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    Link issue(UUID id, UUID user) {
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String token = HexFormat.of().formatHex(secret);
        require(repository.issue(id, user, digest(token)));
        return new Link(token);
    }

    void revoke(UUID id, UUID user) {
        require(repository.revoke(id, user));
    }

    void locate(UUID id, UUID user, double lat, double lon) {
        require(repository.locate(id, user, lat, lon));
    }

    Live read(String token) {
        require(token != null && token.matches("[a-f0-9]{64}"));
        var fix = repository.read(digest(token))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Integer minutes = null;
        if ("ARRIVED".equals(fix.status())) minutes = 0;
        else if (fix.updated() != null) minutes = Arrival.minutes(fix.latitude(), fix.longitude(),
                fix.targetLat(), fix.targetLon());
        return new Live(fix.status(), fix.latitude(), fix.longitude(), fix.updated(), minutes);
    }
}
