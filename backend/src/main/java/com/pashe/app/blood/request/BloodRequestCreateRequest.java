package com.pashe.app.blood.request;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record BloodRequestCreateRequest(

    @NotBlank
    @Pattern(regexp = "(A|B|AB|O)[+-]")
    String bloodGroup,

    @NotNull
    @Positive
    Integer requiredUnits,

    @NotBlank
    @Size(max = 200)
    String hospitalName,

    @NotBlank
    @Pattern(regexp = "NORMAL|URGENT|CRITICAL")
    String urgency,

    @NotNull
    @Future
    OffsetDateTime expiresAt,

    Double hospitalLatitude,
    Double hospitalLongitude,

    @Size(max = 500)
    String hospitalAddress

) {
    public BloodRequestCreateRequest(String bloodGroup, Integer requiredUnits,
            String hospitalName, String urgency, OffsetDateTime expiresAt) {
        this(bloodGroup, requiredUnits, hospitalName, urgency, expiresAt, null, null, null);
    }

    public BloodRequestCreateRequest(String bloodGroup, Integer requiredUnits,
            String hospitalName, String urgency, OffsetDateTime expiresAt,
            Double hospitalLatitude, Double hospitalLongitude) {
        this(bloodGroup, requiredUnits, hospitalName, urgency, expiresAt,
                hospitalLatitude, hospitalLongitude, null);
    }
}
