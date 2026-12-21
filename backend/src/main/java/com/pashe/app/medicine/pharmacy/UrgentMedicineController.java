
package com.pashe.app.medicine.pharmacy;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.pharmacy.UrgentMedicineDtos.*;

@RestController
@RequestMapping("/api/v1/medicine/urgent-requests")
class UrgentMedicineController {
    private final UrgentMedicineService service;

    UrgentMedicineController(UrgentMedicineService service) { this.service = service; }

    @GetMapping
    List<PatientView> list(Principal principal) {
        return service.list(actor(principal));
    }

    @GetMapping("/{id}")
    PatientView get(Principal principal, @PathVariable UUID id) {
        return service.read(actor(principal), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PatientView create(Principal principal, @Valid @RequestBody Create request) {
        return service.create(actor(principal), request);
    }

    @PostMapping("/{id}/expand")
    PatientView widen(Principal principal, @PathVariable UUID id) {
        return service.widen(actor(principal), id);
    }

    @PostMapping("/{id}/allow-alternatives")
    PatientView allowAlternatives(Principal principal, @PathVariable UUID id) {
        return service.allowAlternatives(actor(principal), id);
    }

    @PostMapping("/{id}/reserve")
    PatientView reserve(Principal principal, @PathVariable UUID id, @Valid @RequestBody Reservation request) {
        return service.reserve(actor(principal), id, request.pharmacyId());
    }

    @PostMapping("/{id}/confirm-pickup")
    PatientView complete(Principal principal, @PathVariable UUID id, @Valid @RequestBody Purchase request) {
        return service.complete(actor(principal), id, request);
    }

    @PostMapping("/{id}/cancel")
    PatientView cancel(Principal principal, @PathVariable UUID id) {
        return service.cancel(actor(principal), id);
    }

    @GetMapping("/inbox")
    List<InboxView> inbox(Principal principal) {
        return service.inbox(actor(principal));
    }

    @GetMapping("/inbox/{id}/alternatives/{medicineId}")
    List<Alternative> alternatives(Principal principal, @PathVariable UUID id, @PathVariable UUID medicineId) {
        return service.alternatives(actor(principal), id, medicineId);
    }

    @GetMapping("/inbox/{id}/prescription")
    ResponseEntity<byte[]> prescription(Principal principal, @PathVariable UUID id) {
        var image = service.prescription(actor(principal), id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
            .header("X-Content-Type-Options", "nosniff")
            .contentType(MediaType.parseMediaType(image.contentType())).body(image.bytes());
    }

    @PutMapping("/inbox/{id}/reply")
    InboxView reply(Principal principal, @PathVariable UUID id, @Valid @RequestBody Reply request) {
        return service.reply(actor(principal), id, request);
    }

    @PostMapping("/inbox/{id}/picked-up")
    InboxView pickup(Principal principal, @PathVariable UUID id) {
        return service.collect(actor(principal), id);
    }

    private UUID actor(Principal principal) { return UUID.fromString(principal.getName()); }
}
