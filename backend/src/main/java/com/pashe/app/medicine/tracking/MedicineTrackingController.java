
package com.pashe.app.medicine.tracking;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.tracking.MedicineTrackingDtos.*;

@RestController
@RequestMapping("/api/v1/medicine/tracking")
class MedicineTrackingController {
    private final MedicineTrackingService service;

    MedicineTrackingController(MedicineTrackingService service) {
        this.service = service;
    }

    @GetMapping("/doses")
    List<DoseLog> history(Principal principal,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.history(userId(principal), date);
    }

    @PostMapping("/doses")
    DoseLog record(Principal principal, @Valid @RequestBody RecordDose request) {
        return service.record(userId(principal), request);
    }

    @GetMapping("/stock")
    List<Stock> stock(Principal principal) {
        return service.stock(userId(principal));
    }

    @PostMapping("/stock/{medicineId}")
    Stock addStock(Principal principal, @PathVariable UUID medicineId, @Valid @RequestBody AddStock request) {
        return service.addStock(userId(principal), medicineId, request);
    }

    private UUID userId(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
