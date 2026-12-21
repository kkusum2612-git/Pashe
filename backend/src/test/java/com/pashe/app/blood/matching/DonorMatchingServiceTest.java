package com.pashe.app.blood.matching;

import com.pashe.app.blood.donor.DonorProfile;
import com.pashe.app.blood.donor.DonorProfileRepository;
import com.pashe.app.blood.request.BloodRequest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DonorMatchingServiceTest {
    private final DonorProfileRepository repository = mock(DonorProfileRepository.class);
    private final DonorMatchingService service = new DonorMatchingService(repository, 120, true, "5,10,20,50", "Asia/Dhaka");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-06T01:00:00+06:00");

    @Test
    void loadsAvailableCandidatesWithCutoffAndReturnsNearestMatch() {
        var cutoff = LocalDate.of(2026, 12, 6).minusDays(120);
        var donor = new DonorProfile(UUID.randomUUID(), "O-", "Area", cutoff, true, NOW, NOW, 23.81, 90.4);
        when(repository.findAvailableForMatching(cutoff)).thenReturn(List.of(donor));
        var matches = service.findMatches(request(NOW.plusHours(1)), 0, NOW);
        assertEquals(1, matches.size());
        assertEquals(donor.userId(), matches.getFirst().donorUserId());
        verify(repository).findAvailableForMatching(cutoff);
    }

    @Test
    void skipsCandidateQueryForExpiredRequest() {
        assertTrue(service.findMatches(request(NOW), 0, NOW).isEmpty());
        verifyNoInteractions(repository);
    }

    private static BloodRequest request(OffsetDateTime expires) {
        return new BloodRequest(UUID.randomUUID(), UUID.randomUUID(), "A+", 2, "Test hospital", "URGENT",
                expires, 0, 0, "ACTIVE", NOW.minusHours(1), NOW, 23.8, 90.4, null);
    }
}
