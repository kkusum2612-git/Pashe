
package com.pashe.app.ambulance.booking.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
public class BookingPolicy {

    private final List<BigDecimal> searchRadii;
    private final Duration broadcastTimeout;
    private final Duration locationMaxAge;

    public BookingPolicy(
            @Value("${pashe.ambulance.booking.first-radius-km:2}")
            BigDecimal firstRadius,

            @Value("${pashe.ambulance.booking.second-radius-km:5}")
            BigDecimal secondRadius,

            @Value("${pashe.ambulance.booking.third-radius-km:10}")
            BigDecimal thirdRadius,

            @Value("${pashe.ambulance.booking.broadcast-timeout-seconds:30}")
            long broadcastTimeoutSeconds,

            @Value("${pashe.ambulance.booking.location-max-age-seconds:300}")
            long locationMaxAgeSeconds
    ) {
        if (firstRadius.signum() <= 0
                || secondRadius.compareTo(firstRadius) <= 0
                || thirdRadius.compareTo(secondRadius) <= 0) {
            throw new IllegalArgumentException(
                    "Search radii must be positive and increasing"
            );
        }

        if (broadcastTimeoutSeconds <= 0
                || locationMaxAgeSeconds <= 0) {
            throw new IllegalArgumentException(
                    "Booking durations must be positive"
            );
        }

        this.searchRadii = List.of(
                firstRadius,
                secondRadius,
                thirdRadius
        );

        this.broadcastTimeout =
                Duration.ofSeconds(broadcastTimeoutSeconds);

        this.locationMaxAge =
                Duration.ofSeconds(locationMaxAgeSeconds);
    }

    public BigDecimal radiusForRound(int round) {
        if (round < 1 || round > searchRadii.size()) {
            throw new IllegalArgumentException(
                    "Invalid broadcast round"
            );
        }

        return searchRadii.get(round - 1);
    }

    public int maxRounds() {
        return searchRadii.size();
    }

    public Instant nextDeadline(Instant now) {
        return now.plus(broadcastTimeout);
    }

    public Instant locationCutoff(Instant now) {
        return now.minus(locationMaxAge);
    }
}
