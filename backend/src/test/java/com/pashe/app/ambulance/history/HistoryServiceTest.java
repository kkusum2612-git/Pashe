package com.pashe.app.ambulance.history;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HistoryServiceTest {
    private final HistoryRepository repo = mock(HistoryRepository.class);
    private final HistoryService service = new HistoryService(repo);
    private final UUID id = UUID.randomUUID(), user = UUID.randomUUID();
    private final Trip trip = new Trip(id, Instant.EPOCH, new BigDecimal("3.500"),
            new BigDecimal("500.00"), new BigDecimal("40.00"), new BigDecimal("140.00"),
            new BigDecimal("640.00"), "BDT", 4);

    @Test void missingOrIneligibleTripIsPrivate() {
        when(repo.completed(id, user)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.completed(id, user)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> service.rate(id, user, 3)).getStatusCode().value());
    }

    @Test void invalidRatingsNeverReachDatabase() {
        for (int stars : new int[]{0, 6}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                    () -> service.rate(id, user, stars)).getStatusCode().value());
        }
        verifyNoInteractions(repo);
    }

    @Test void firstRatingWins() {
        when(repo.rate(id, user, 4)).thenReturn(true, false);
        when(repo.completed(id, user)).thenReturn(Optional.of(trip));
        service.rate(id, user, 4);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.rate(id, user, 4)).getStatusCode().value());
    }

    @Test void receiptUsesStoredBreakdown() {
        String pdf = new String(ReceiptPdf.render(trip), StandardCharsets.US_ASCII);
        assertTrue(pdf.startsWith("%PDF-1.4"));
        for (String field : new String[]{id.toString(), "BDT 500.00", "BDT 40.00",
                "3.500 km", "BDT 140.00", "BDT 640.00"}) assertTrue(pdf.contains(field));
        assertTrue(pdf.endsWith("%%EOF\n"));
    }
}
