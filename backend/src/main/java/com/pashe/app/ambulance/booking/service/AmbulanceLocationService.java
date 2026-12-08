
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.booking.dto.BookingDtos.*;
import com.pashe.app.ambulance.booking.model.AmbulanceLocation;
import com.pashe.app.ambulance.booking.repository.AmbulanceLocationRepository;

import com.pashe.app.ambulance.profile.AmbulanceProfile;
import com.pashe.app.ambulance.profile.AmbulanceProfileRepository;
import com.pashe.app.ambulance.profile.VerificationStatus;

import com.pashe.app.ambulance.fare.FareDtos.Coordinates;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import static com.pashe.app.ambulance.booking.service.BookingException.Kind.*;

@Service
public class AmbulanceLocationService {

    private final AmbulanceProfileRepository profileRepository;
    private final AmbulanceLocationRepository locationRepository;
    private final Validator validator;

    public AmbulanceLocationService(
            AmbulanceProfileRepository profileRepository,
            AmbulanceLocationRepository locationRepository,
            Validator validator
    ) {
        this.profileRepository = profileRepository;
        this.locationRepository = locationRepository;
        this.validator = validator;
    }

    @Transactional
    public AmbulanceLocationResponse updateLocation(
            UUID operatorId,
            UUID ambulanceId,
            UpdateLocationRequest request
    ) {

        if (request == null
                || !validator.validate(request).isEmpty()) {

            throw new BookingException(
                    INVALID_REQUEST,
                    "Invalid ambulance location"
            );
        }

        AmbulanceProfile profile = profileRepository
                .findByIdForUpdate(ambulanceId)
                .orElseThrow(() -> new BookingException(
                        NOT_FOUND,
                        "Ambulance not found"
                ));

        if (!profile.getOperatorId().equals(operatorId)) {

            throw new BookingException(
                    FORBIDDEN,
                    "You do not own this ambulance"
            );
        }

        if (profile.getVerificationStatus()
                != VerificationStatus.APPROVED) {

            throw new BookingException(
                    CONFLICT,
                    "Ambulance must be approved first"
            );
        }

        BigDecimal latitude = request.coordinates()
                .latitude()
                .setScale(7, RoundingMode.HALF_UP);

        BigDecimal longitude = request.coordinates()
                .longitude()
                .setScale(7, RoundingMode.HALF_UP);

        AmbulanceLocation location = locationRepository
                .findById(ambulanceId)
                .orElse(null);

        if (location == null) {

            location = new AmbulanceLocation(
                    ambulanceId,
                    latitude,
                    longitude
            );

        } else {

            location.updateLocation(
                    latitude,
                    longitude
            );
        }

        AmbulanceLocation saved =
                locationRepository.saveAndFlush(location);

        return new AmbulanceLocationResponse(
                saved.getAmbulanceId(),
                new Coordinates(
                        saved.getLatitude(),
                        saved.getLongitude()
                ),
                saved.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public AmbulanceLocationResponse getMyLocation(
            UUID operatorId,
            UUID ambulanceId
    ) {

        AmbulanceProfile profile = profileRepository
                .findById(ambulanceId)
                .orElseThrow(() -> new BookingException(
                        NOT_FOUND,
                        "Ambulance not found"
                ));

        if (!profile.getOperatorId().equals(operatorId)) {

            throw new BookingException(
                    FORBIDDEN,
                    "You do not own this ambulance"
            );
        }

        AmbulanceLocation location = locationRepository
                .findById(ambulanceId)
                .orElseThrow(() -> new BookingException(
                        NOT_FOUND,
                        "Ambulance location is not available"
                ));

        return new AmbulanceLocationResponse(
                location.getAmbulanceId(),
                new Coordinates(
                        location.getLatitude(),
                        location.getLongitude()
                ),
                location.getUpdatedAt()
        );
    }
}
