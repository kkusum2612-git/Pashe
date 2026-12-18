package com.pashe.app.blood.donor;

import java.util.UUID;
import com.pashe.app.blood.matching.LocationCoordinates;
import com.pashe.app.healthpassport.HealthPassportRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DonorProfileService {

    private final DonorProfileRepository repository;
    private final HealthPassportRepository medical;

    public DonorProfileService(DonorProfileRepository repository, HealthPassportRepository medical) {
        this.repository = repository;
        this.medical = medical;
    }

    @Transactional(readOnly = true)
    public DonorProfile getProfile(UUID userId) {
        return repository.findByUserId(userId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Donor profile not found"
            ));
    }

    @Transactional
    public DonorProfile saveProfile(
            UUID userId,
            DonorProfileRequest request) {

        LocationCoordinates.validateOptional(request.latitude(), request.longitude());
        medical.lockUser(userId);
        medical.saveBloodGroup(userId, request.bloodGroup());
        return repository.save(userId, request);
    }

    /** The unified editor uses PATCH: preferences cannot overwrite a newer medical group. */
    @Transactional
    public DonorProfile savePreferences(UUID userId, DonorProfileRequest request) {
        LocationCoordinates.validateOptional(request.latitude(), request.longitude());
        medical.lockUser(userId);
        String group = medical.findBloodGroup(userId).orElse("UNKNOWN");
        if ("UNKNOWN".equals(group) || !group.equals(request.bloodGroup())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Confirm your current blood group in My Profile");
        }
        return repository.save(userId, request);
    }
}
