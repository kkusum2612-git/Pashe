
package com.pashe.app.medicine.tracking;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.tracking.MedicineCircleDtos.*;

@RestController
@RequestMapping("/api/v1/medicine/tracking/circle")
class MedicineCircleController {
    private final MedicineCircleService service;

    MedicineCircleController(MedicineCircleService service) {
        this.service = service;
    }

    @GetMapping("/permissions")
    List<Permission> permissions(Principal principal) {
        return service.permissions(id(principal));
    }

    @PutMapping("/permissions/{membershipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void permission(Principal principal, @PathVariable UUID membershipId, @Valid @RequestBody Preference request) {
        service.changePermission(id(principal), membershipId, request.enabled());
    }

    @GetMapping("/alerts")
    List<Alert> alerts(Principal principal) {
        return service.inbox(id(principal));
    }

    @PostMapping("/alerts/{alertId}/checking")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void checking(Principal principal, @PathVariable UUID alertId) {
        service.markChecking(id(principal), alertId);
    }

    @PostMapping("/alerts/{alertId}/given")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void given(Principal principal, @PathVariable UUID alertId) {
        service.markGiven(id(principal), alertId);
    }

    private UUID id(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
