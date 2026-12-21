package com.pashe.app.healthpassport;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/health-passport/emergency")
public class EmergencyPassportController {
    private final HealthPassportService service;

    public EmergencyPassportController(HealthPassportService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<HealthPassport> get(@RequestHeader(value = "X-Passport-Token", required = false) String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .body(service.emergency(token));
    }
}
