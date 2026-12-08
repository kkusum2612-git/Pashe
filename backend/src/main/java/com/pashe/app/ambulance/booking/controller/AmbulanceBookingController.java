
package com.pashe.app.ambulance.booking.controller;

import com.pashe.app.ambulance.booking.dto.BookingDtos.*;
import com.pashe.app.ambulance.booking.model.BookingStatus;
import com.pashe.app.ambulance.booking.service.*;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ambulance")
@PreAuthorize("isAuthenticated()")
public class AmbulanceBookingController {

    private final AmbulanceBookingService bookingService;

    private final BookingQueryService queryService;

    private final BookingAcceptanceService acceptanceService;

    private final AmbulanceLocationService locationService;

    public AmbulanceBookingController(
            AmbulanceBookingService bookingService,
            BookingQueryService queryService,
            BookingAcceptanceService acceptanceService,
            AmbulanceLocationService locationService
    ) {
        this.bookingService = bookingService;
        this.queryService = queryService;
        this.acceptanceService = acceptanceService;
        this.locationService = locationService;
    }

    // =========================================
    // Requester: create booking
    // =========================================

    @PostMapping("/bookings")
    public ResponseEntity<CreatedBooking> createBooking(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateBookingRequest request
    ) {

        UUID bookingId = bookingService.createBooking(
                userId(jwt),
                request
        );

        URI location = URI.create(
                "/api/v1/ambulance/bookings/" + bookingId
        );

        return ResponseEntity.created(location)
                .body(new CreatedBooking(bookingId));
    }

    public record CreatedBooking(UUID id) {
    }

    // =========================================
    // Requester: retrieve own bookings
    // =========================================

    @GetMapping("/bookings/my")
    public List<BookingResponse> getMyBookings(
            @AuthenticationPrincipal Jwt jwt
    ) {

        return queryService.getMyBookings(
                userId(jwt)
        );
    }

    // =========================================
    // Retrieve individual booking
    // =========================================

    @GetMapping("/bookings/{id}")
    public BookingResponse getBooking(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id
    ) {

        return queryService.getBooking(
                userId(jwt),
                id
        );
    }

    // =========================================
    // Cancel booking
    // =========================================

    @PostMapping("/bookings/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelBooking(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody(
                    required = false
            ) CancelBookingRequest request
    ) {

        bookingService.cancelBooking(
                userId(jwt),
                id,
                request == null
                        ? null
                        : request.reason()
        );
    }

    // =========================================
    // Operator: incoming offers
    // =========================================

    @GetMapping("/operator/offers")
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    public List<BookingOfferResponse> getMyOffers(
            @AuthenticationPrincipal Jwt jwt
    ) {

        return queryService.getMyOffers(
                userId(jwt)
        );
    }

    // =========================================
    // Operator: accept offer
    // =========================================

    @PostMapping(
            "/bookings/{id}/offers/{offerId}/accept"
    )
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acceptOffer(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID offerId
    ) {

        acceptanceService.acceptOffer(
                userId(jwt),
                id,
                offerId
        );
    }

    // =========================================
    // Operator: decline offer
    // =========================================

    @PostMapping(
            "/bookings/{id}/offers/{offerId}/decline"
    )
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void declineOffer(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID offerId
    ) {

        acceptanceService.declineOffer(
                userId(jwt),
                id,
                offerId
        );
    }

    // =========================================
    // Operator: retrieve active trips
    // =========================================

    @GetMapping("/operator/trips")
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    public List<BookingResponse> getMyTrips(
            @AuthenticationPrincipal Jwt jwt
    ) {

        return queryService.getMyTrips(
                userId(jwt)
        );
    }

    // =========================================
    // Operator: mark arrived
    // =========================================

    @PostMapping("/bookings/{id}/arrive")
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markArrived(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id
    ) {

        bookingService.advanceTrip(
                userId(jwt),
                id,
                BookingStatus.ARRIVED
        );
    }

    // =========================================
    // Operator: start trip
    // =========================================

    @PostMapping("/bookings/{id}/start")
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void startTrip(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id
    ) {

        bookingService.advanceTrip(
                userId(jwt),
                id,
                BookingStatus.IN_PROGRESS
        );
    }

    // =========================================
    // Operator: complete trip
    // =========================================

    @PostMapping("/bookings/{id}/complete")
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void completeTrip(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id
    ) {

        bookingService.advanceTrip(
                userId(jwt),
                id,
                BookingStatus.COMPLETED
        );
    }

    // =========================================
    // Operator: update vehicle location
    // =========================================

    @PutMapping("/operator/{ambulanceId}/location")
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    public AmbulanceLocationResponse updateLocation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID ambulanceId,
            @Valid @RequestBody UpdateLocationRequest request
    ) {

        return locationService.updateLocation(
                userId(jwt),
                ambulanceId,
                request
        );
    }

    // =========================================
    // Operator: retrieve own vehicle location
    // =========================================

    @GetMapping("/operator/{ambulanceId}/location")
    @PreAuthorize("hasRole('AMBULANCE_OPERATOR')")
    public AmbulanceLocationResponse getMyLocation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID ambulanceId
    ) {

        return locationService.getMyLocation(
                userId(jwt),
                ambulanceId
        );
    }

    // =========================================
    // Authenticated user ID
    // =========================================

    private UUID userId(Jwt jwt) {

        return UUID.fromString(
                jwt.getSubject()
        );
    }
}
