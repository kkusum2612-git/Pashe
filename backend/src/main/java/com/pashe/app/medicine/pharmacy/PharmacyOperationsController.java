
package com.pashe.app.medicine.pharmacy;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.pharmacy.PharmacyOperationsDtos.*;

@RestController
@RequestMapping("/api/v1/medicine/pharmacies")
class PharmacyOperationsController {
    private final PharmacyOperationsService service;

    PharmacyOperationsController(PharmacyOperationsService service) {
        this.service = service;
    }

    @GetMapping
    List<Shop> directory(@RequestParam(defaultValue = "") String query) {
        return service.directory(query);
    }

    @GetMapping("/{id}/stock")
    List<PublicStock> publicStock(@PathVariable UUID id, @RequestParam(defaultValue = "") String query) {
        return service.publicStock(id, query);
    }

    @GetMapping("/application/hours")
    Hours hours(Principal principal) {
        return service.hours(id(principal));
    }

    @PutMapping("/application/hours")
    Hours hours(Principal principal, @Valid @RequestBody HoursRequest request) {
        return service.saveHours(id(principal), request);
    }

    @PutMapping("/application/hours/override")
    Hours override(Principal principal, @Valid @RequestBody OverrideRequest request) {
        return service.override(id(principal), request);
    }

    @GetMapping("/application/stock")
    List<Stock> ownStock(Principal principal, @RequestParam(defaultValue = "") String query) {
        return service.ownStock(id(principal), query);
    }

    @PutMapping("/application/stock/{medicineId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void stock(Principal principal, @PathVariable UUID medicineId, @Valid @RequestBody StockInput request) {
        service.stock(id(principal), medicineId, request);
    }

    private UUID id(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
