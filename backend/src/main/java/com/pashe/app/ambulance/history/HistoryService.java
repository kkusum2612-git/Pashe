package com.pashe.app.ambulance.history;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
class HistoryService {
    private final HistoryRepository repository;

    HistoryService(HistoryRepository repository) {
        this.repository = repository;
    }

    Trip completed(UUID id, UUID user) {
        return repository.completed(id, user)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    void rate(UUID id, UUID user, int stars) {
        if (stars < 1 || stars > 5) throw new ResponseStatusException(BAD_REQUEST);
        if (!repository.rate(id, user, stars)) {
            completed(id, user);
            throw new ResponseStatusException(CONFLICT, "Trip already rated");
        }
    }
}
