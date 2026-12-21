package com.pashe.app.ambulance.tracking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ambulance")
public class TrackingController {
    private final TrackingService service;

    TrackingController(TrackingService service) {
        this.service = service;
    }

    record Position(@NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                    @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}

    @GetMapping("/tracking")
    ResponseEntity<List<TrackingRepository.Trip>> trips(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.trips(UUID.fromString(principal.getName())));
    }

    @PostMapping("/tracking/{id}")
    ResponseEntity<TrackingService.Link> issue(@PathVariable("id") UUID id, Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.issue(id, UUID.fromString(principal.getName())));
    }

    @DeleteMapping("/tracking/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@PathVariable("id") UUID id, Principal principal) {
        service.revoke(id, UUID.fromString(principal.getName()));
    }

    @PutMapping("/operator/tracking/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void locate(@PathVariable("id") UUID id, Principal principal, @Valid @RequestBody Position point) {
        service.locate(id, UUID.fromString(principal.getName()), point.latitude(), point.longitude());
    }

    @GetMapping("/tracking/live")
    ResponseEntity<TrackingService.Live> live(
            @RequestHeader(value = "X-Tracking-Token", required = false) String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.read(token));
    }
}
