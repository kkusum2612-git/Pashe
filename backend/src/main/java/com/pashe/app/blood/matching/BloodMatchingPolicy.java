package com.pashe.app.blood.matching;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Immutable, validated deployment settings for preliminary donor matching. */
public record BloodMatchingPolicy(
        int cooldownDays,
        boolean allowCompatibleGroups,
        List<Double> radiiKm,
        ZoneId donationDateZone) {

    public BloodMatchingPolicy {
        if (cooldownDays < 1) {
            throw new IllegalArgumentException("Matching cooldown must be positive");
        }
        radiiKm = List.copyOf(radiiKm);
        if (radiiKm.isEmpty()) {
            throw new IllegalArgumentException("At least one search radius is required");
        }
        double previous = 0;
        for (double radius : radiiKm) {
            if (!Double.isFinite(radius) || radius <= previous || radius > 20000) {
                throw new IllegalArgumentException("Search radii must be finite, positive and strictly increasing");
            }
            previous = radius;
        }
        Objects.requireNonNull(donationDateZone, "Donation date zone is required");
    }

    public static BloodMatchingPolicy fromSettings(int cooldownDays,
            boolean allowCompatibleGroups, String radii, String zone) {
        return new BloodMatchingPolicy(cooldownDays, allowCompatibleGroups,
                Arrays.stream(radii.split(",", -1)).map(String::strip)
                        .map(Double::valueOf).toList(), ZoneId.of(zone));
    }

    public double radiusAtStage(int stage) {
        return radiiKm.get(stage);
    }

    public boolean canExpand(int stage) {
        return stage >= 0 && stage < radiiKm.size() - 1;
    }
}
