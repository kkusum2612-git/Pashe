package com.pashe.app.blood.matching;

import com.pashe.app.blood.donor.DonorProfile;
import com.pashe.app.blood.request.BloodRequest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DonorMatchingEngineTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-06T01:00:00+06:00");
    private static final UUID REQUESTER = UUID.randomUUID();
    private static final BloodMatchingPolicy POLICY = BloodMatchingPolicy.fromSettings(120, true,
            "5,10,20,50", "Asia/Dhaka");
    private final DonorMatchingEngine engine = new DonorMatchingEngine(POLICY);

    @Test
    void checksAllRedCellCompatibilityPairsInDonorToRecipientDirection() {
        String[] groups = {"O-", "O+", "A-", "A+", "B-", "B+", "AB-", "AB+"};
        // Rows are donors; columns are recipients in the order above.
        String[] expected = {"11111111", "01010101", "00110011", "00010001",
                "00001111", "00000101", "00000011", "00000001"};
        for (int donor = 0; donor < groups.length; donor++) {
            for (int recipient = 0; recipient < groups.length; recipient++) {
                assertEquals(expected[donor].charAt(recipient) == '1',
                        engine.compatible(groups[donor], groups[recipient]),
                        groups[donor] + " -> " + groups[recipient]);
            }
        }
        assertFalse(engine.compatible("unknown", "AB+"));
        assertFalse(engine.compatible("O-", null));
    }

    @Test
    void allowsExactGroupOnlyWhenConfigured() {
        var exact = new DonorMatchingEngine(BloodMatchingPolicy.fromSettings(120, false,
                "5,10", "Asia/Dhaka"));
        assertTrue(exact.compatible("A+", "A+"));
        assertFalse(exact.compatible("O-", "A+"));
    }

    @Test
    void computesGreatCircleDistanceAndValidatesInput() {
        assertEquals(0, DonorMatchingEngine.distanceKm(23.8, 90.4, 23.8, 90.4), 0.000001);
        assertEquals(111.195, DonorMatchingEngine.distanceKm(0, 0, 1, 0), 0.01);
        assertEquals(22.239, DonorMatchingEngine.distanceKm(0, 179.9, 0, -179.9), 0.01);
        assertThrows(IllegalArgumentException.class, () -> DonorMatchingEngine.distanceKm(91, 0, 0, 0));
    }

    @Test
    void filtersIneligibleDonorsAndSortsNearestFirst() {
        LocalDate cutoff = engine.lastDonationCutoff(NOW);
        var closest = donor(UUID.randomUUID(), "A+", true, null, 23.81, 90.4);
        var eligible = donor(UUID.randomUUID(), "O-", true, cutoff, 23.83, 90.4);
        var far = donor(UUID.randomUUID(), "A+", true, null, 23.86, 90.4);
        var candidates = List.of(far, eligible, closest,
                donor(REQUESTER, "A+", true, null, 23.8, 90.4),
                donor(UUID.randomUUID(), "B+", true, null, 23.8, 90.4),
                donor(UUID.randomUUID(), "A+", false, null, 23.8, 90.4),
                donor(UUID.randomUUID(), "A+", true, cutoff.plusDays(1), 23.8, 90.4),
                donor(UUID.randomUUID(), "A+", true, LocalDate.of(2027, 1, 1), 23.8, 90.4),
                donor(UUID.randomUUID(), "A+", true, null, null, null),
                donor(UUID.randomUUID(), "A+", true, null, Double.NaN, 90.4));
        var request = request("ACTIVE", NOW.plusHours(1), 0, 0, 23.8, 90.4);
        assertEquals(List.of(closest.userId(), eligible.userId()), ids(engine.findMatches(request, candidates, 0, NOW)));
        assertEquals(List.of(closest.userId(), eligible.userId(), far.userId()), ids(engine.findMatches(request, candidates, 1, NOW)));
    }

    @Test
    void calculatesCooldownInConfiguredLocalDateZone() {
        assertEquals(LocalDate.of(2026, 12, 6).minusDays(120), engine.lastDonationCutoff(NOW));
        assertEquals(engine.lastDonationCutoff(NOW), engine.lastDonationCutoff(NOW.withOffsetSameInstant(java.time.ZoneOffset.UTC)));
    }

    @Test
    void excludesClosedExpiredCoveredAndUnlocatedRequests() {
        var candidate = donor(UUID.randomUUID(), "A+", true, null, 23.8, 90.4);
        var requests = List.of(
                request("EXPIRED", NOW.plusHours(1), 0, 0, 23.8, 90.4),
                request("FULFILLED", NOW.plusHours(1), 0, 0, 23.8, 90.4),
                request("ACTIVE", NOW, 0, 0, 23.8, 90.4),
                request("ACTIVE", NOW.plusHours(1), 2, 0, 23.8, 90.4),
                request("ACTIVE", NOW.plusHours(1), 0, 2, 23.8, 90.4),
                request("ACTIVE", NOW.plusHours(1), 0, 0, null, null));
        for (var request : requests) {
            assertTrue(engine.findMatches(request, List.of(candidate), 0, NOW).isEmpty());
        }
        assertTrue(engine.needsMoreDonors(request("ACTIVE", NOW.plusHours(1), 1, 1, 23.8, 90.4), NOW));
    }

    @Test
    void validatesConfigAndBoundsExpansion() {
        assertEquals(5.0, POLICY.radiusAtStage(0));
        assertEquals(50.0, POLICY.radiusAtStage(3));
        assertTrue(POLICY.canExpand(2));
        assertFalse(POLICY.canExpand(3));
        assertThrows(IndexOutOfBoundsException.class, () -> POLICY.radiusAtStage(4));
        assertThrows(IllegalArgumentException.class, () -> BloodMatchingPolicy.fromSettings(120, true, "10,5", "Asia/Dhaka"));
        assertThrows(IllegalArgumentException.class, () -> BloodMatchingPolicy.fromSettings(0, true, "5", "Asia/Dhaka"));
        assertThrows(IllegalArgumentException.class, () -> BloodMatchingPolicy.fromSettings(120, true, "NaN", "Asia/Dhaka"));
    }

    private static List<UUID> ids(List<DonorMatchingEngine.Match> matches) {
        return matches.stream().map(DonorMatchingEngine.Match::donorUserId).toList();
    }

    private static DonorProfile donor(UUID id, String group, boolean available,
            LocalDate lastDonation, Double latitude, Double longitude) {
        return new DonorProfile(id, group, "Test area", lastDonation, available,
                NOW, NOW, latitude, longitude);
    }

    private static BloodRequest request(String status, OffsetDateTime expires,
            int accepted, int confirmed, Double latitude, Double longitude) {
        return new BloodRequest(UUID.randomUUID(), REQUESTER, "A+", 2, "Test hospital", "URGENT",
                expires, accepted, confirmed, status, NOW.minusHours(1), NOW, latitude, longitude, null);
    }
}
