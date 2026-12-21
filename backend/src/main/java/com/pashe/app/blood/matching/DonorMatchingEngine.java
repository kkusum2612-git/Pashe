package com.pashe.app.blood.matching;

import com.pashe.app.blood.donor.DonorProfile;
import com.pashe.app.blood.request.BloodRequest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Pure matching rules, with no database, web or notification dependencies. */
public final class DonorMatchingEngine {
    private static final double EARTH_RADIUS_KM = 6371.0088;
    // Recipient -> possible red-cell donor groups (not a clinical clearance).
    private static final Map<String, Set<String>> RED_CELL_DONORS = Map.of(
            "O-", Set.of("O-"),
            "O+", Set.of("O-", "O+"),
            "A-", Set.of("O-", "A-"),
            "A+", Set.of("O-", "O+", "A-", "A+"),
            "B-", Set.of("O-", "B-"),
            "B+", Set.of("O-", "O+", "B-", "B+"),
            "AB-", Set.of("O-", "A-", "B-", "AB-"),
            "AB+", Set.of("O-", "O+", "A-", "A+", "B-", "B+", "AB-", "AB+"));

    private final BloodMatchingPolicy policy;

    public DonorMatchingEngine(BloodMatchingPolicy policy) {
        this.policy = policy;
    }

    /** Internal result only. Never expose donor identifiers or coordinates publicly. */
    public record Match(UUID donorUserId, double distanceKm) {}

    public boolean compatible(String donorGroup, String requestedGroup) {
        if (donorGroup == null || requestedGroup == null) return false;
        Set<String> compatibleDonors = RED_CELL_DONORS.get(requestedGroup);
        return compatibleDonors != null && compatibleDonors.contains(donorGroup)
                && (policy.allowCompatibleGroups() || donorGroup.equals(requestedGroup));
    }

    public LocalDate lastDonationCutoff(OffsetDateTime now) {
        return now.atZoneSameInstant(policy.donationDateZone()).toLocalDate()
                .minusDays(policy.cooldownDays());
    }

    public boolean needsMoreDonors(BloodRequest request, OffsetDateTime now) {
        // Prototype assumes one potential unit per accepted donor. Acceptance is NOT confirmation.
        return "ACTIVE".equals(request.status()) && request.expiresAt().isAfter(now)
                && request.requiredUnits() > Math.max(request.acceptedDonorsCount(), request.confirmedUnits());
    }

    public boolean canSearch(BloodRequest request, OffsetDateTime now) {
        return needsMoreDonors(request, now)
                && request.bloodGroup() != null && RED_CELL_DONORS.containsKey(request.bloodGroup())
                && validCoordinates(request.hospitalLatitude(), request.hospitalLongitude());
    }

    public List<Match> findMatches(BloodRequest request, Collection<DonorProfile> candidates,
            int stage, OffsetDateTime now) {
        double radiusKm = policy.radiusAtStage(stage);
        if (!canSearch(request, now)) return List.of();
        LocalDate cutoff = lastDonationCutoff(now);
        return candidates.stream()
                .filter(donor -> !request.requesterUserId().equals(donor.userId()))
                .filter(DonorProfile::available)
                .filter(donor -> compatible(donor.bloodGroup(), request.bloodGroup()))
                .filter(donor -> donor.lastDonationDate() == null
                        || !donor.lastDonationDate().isAfter(cutoff))
                .filter(donor -> validCoordinates(donor.latitude(), donor.longitude()))
                .map(donor -> new Match(donor.userId(), distanceKm(
                        request.hospitalLatitude(), request.hospitalLongitude(),
                        donor.latitude(), donor.longitude())))
                .filter(match -> match.distanceKm() <= radiusKm)
                .sorted(Comparator.comparingDouble(Match::distanceKm)
                        .thenComparing(Match::donorUserId))
                .toList();
    }

    private static boolean validCoordinates(Double latitude, Double longitude) {
        return latitude != null && longitude != null
                && Double.isFinite(latitude) && Double.isFinite(longitude)
                && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }

    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        if (!validCoordinates(lat1, lon1) || !validCoordinates(lat2, lon2)) {
            throw new IllegalArgumentException("Invalid latitude or longitude");
        }
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(dLon / 2), 2);
        a = Math.max(0, Math.min(1, a));
        return 2 * EARTH_RADIUS_KM * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
