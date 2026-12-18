package com.pashe.app.healthpassport;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/health-passport/me")
public class HealthPassportController {
    private final HealthPassportService service;

    public HealthPassportController(HealthPassportService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<HealthPassportOwnerView> get(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(id(principal)));
    }

    @PutMapping
    public ResponseEntity<HealthPassportOwnerView> save(Principal principal,
            @Valid @RequestBody HealthPassportRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.save(id(principal), request));
    }

    @PostMapping("/token")
    public ResponseEntity<HealthPassportService.IssuedToken> issue(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.issue(id(principal)));
    }

    @DeleteMapping("/token")
    public ResponseEntity<Void> revoke(Principal principal) {
        service.revoke(id(principal));
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    private UUID id(Principal principal) { return UUID.fromString(principal.getName()); }
}
