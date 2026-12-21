package com.pashe.app.blood.matching;

import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/blood/donor-alerts")
public class DonorAlertController {
    private final DonorAlertService service;

    public DonorAlertController(DonorAlertService service) { this.service = service; }

    @GetMapping
    public List<DonorAlertView> inbox(Principal principal) {
        return service.inbox(UUID.fromString(principal.getName()));
    }

    @PostMapping("/{requestId}/accept")
    public DonorAlertView accept(Principal principal, @PathVariable UUID requestId) {
        return service.respond(UUID.fromString(principal.getName()), requestId, DonorAlertService.Response.ACCEPTED);
    }

    @PostMapping("/{requestId}/decline")
    public DonorAlertView decline(Principal principal, @PathVariable UUID requestId) {
        return service.respond(UUID.fromString(principal.getName()), requestId, DonorAlertService.Response.DECLINED);
    }
}
