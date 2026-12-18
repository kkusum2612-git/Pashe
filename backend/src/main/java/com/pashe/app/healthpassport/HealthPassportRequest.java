package com.pashe.app.healthpassport;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record HealthPassportRequest(
        @NotBlank @Pattern(regexp = "A[+-]|B[+-]|AB[+-]|O[+-]|UNKNOWN") String bloodGroup,
        @NotNull @Size(max = 2000) String allergies,
        @NotNull @Size(max = 2000) String medicalConditions,
        @NotNull @Size(max = 2000) String currentMedicines,
        @NotNull @Size(max = 1000) String emergencyContacts) {}
