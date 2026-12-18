package com.pashe.app.ambulance.tracking;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrackingServiceTest {
    private final TrackingRepository repo = mock(TrackingRepository.class);
    private final TrackingService service = new TrackingService(repo);
    private final UUID id = UUID.randomUUID(), user = UUID.randomUUID();

    @Test void onlyDigestIsStoredAndLookupUsesIt() {
        when(repo.issue(eq(id), eq(user), anyString())).thenReturn(true);
        String token = service.issue(id, user).token();
        var hash = ArgumentCaptor.forClass(String.class);
        verify(repo).issue(eq(id), eq(user), hash.capture());
        assertNotEquals(token, hash.getValue());
        when(repo.read(hash.getValue())).thenReturn(Optional.of(
                new TrackingRepository.Fix("ASSIGNED", 0d, 0d, Instant.now(), 0, .01)));
        assertEquals(3, service.read(token).minutes().intValue());
    }

    @Test void missingFixHasNoEstimate() {
        when(repo.read(anyString())).thenReturn(Optional.of(
                new TrackingRepository.Fix("IN_PROGRESS", null, null, null, 0, 0)));
        assertNull(service.read("a".repeat(64)).minutes());
    }

    @Test void invalidAndExpiredLinksFailClosed() {
        assertThrows(ResponseStatusException.class, () -> service.read("bad"));
        verifyNoInteractions(repo);
        assertThrows(ResponseStatusException.class, () -> service.read("a".repeat(64)));
    }

    @Test void rejectedWritesAreReported() {
        assertThrows(ResponseStatusException.class, () -> service.issue(id, user));
        assertThrows(ResponseStatusException.class, () -> service.revoke(id, user));
        assertThrows(ResponseStatusException.class, () -> service.locate(id, user, 0, 0));
    }
}
