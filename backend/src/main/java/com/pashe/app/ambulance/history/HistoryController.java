package com.pashe.app.ambulance.history;

import java.security.Principal;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ambulance/history/{id}")
public class HistoryController {
    private final HistoryService service;

    HistoryController(HistoryService service) {
        this.service = service;
    }

    record Rating(Integer stars) {}

    @GetMapping("/rating")
    ResponseEntity<Rating> rating(@PathVariable("id") UUID id, Principal user) {
        Trip trip = service.completed(id, UUID.fromString(user.getName()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Rating(trip.rating()));
    }

    @PostMapping("/rating/{stars}")
    ResponseEntity<Void> rate(@PathVariable("id") UUID id, @PathVariable("stars") int stars,
                              Principal user) {
        service.rate(id, UUID.fromString(user.getName()), stars);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/receipt", produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> receipt(@PathVariable("id") UUID id, Principal user) {
        Trip trip = service.completed(id, UUID.fromString(user.getName()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=pashe-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF).body(ReceiptPdf.render(trip));
    }
}
