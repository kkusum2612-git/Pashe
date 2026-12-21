package com.pashe.app.guardian.checkin;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/guardian/check-ins")
public class CheckInController {
 private final CheckInService service;public CheckInController(CheckInService service){this.service=service;}
 @GetMapping("/settings") public CheckInService.Settings settings(Authentication a){return service.settings(UUID.fromString(a.getName()));}
 @PatchMapping("/settings") public CheckInService.Settings save(Authentication a,@RequestBody CheckInService.Settings settings){return service.save(UUID.fromString(a.getName()),settings);}
 @GetMapping("/today") public List<CheckInRepository.Occurrence> today(Authentication a){return service.today(UUID.fromString(a.getName()));}
 @GetMapping("/history") public List<CheckInRepository.Occurrence> history(Authentication a,@RequestParam(defaultValue="0") int page){return service.history(UUID.fromString(a.getName()),page);}
 @PostMapping("/{id}/complete") @ResponseStatus(HttpStatus.NO_CONTENT) public void complete(Authentication a,@PathVariable UUID id){service.complete(UUID.fromString(a.getName()),id);}
}
