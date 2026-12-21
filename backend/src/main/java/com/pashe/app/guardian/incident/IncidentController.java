package com.pashe.app.guardian.incident;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/guardian")
public class IncidentController {
 private final IncidentService service;
 public IncidentController(IncidentService service) { this.service=service; }
 private UUID actor(Authentication a) { return UUID.fromString(a.getName()); }
 public record Start(@NotNull UUID idempotencyKey,@Size(max=300) String pickupAddress) {}
 public record Remote(@NotNull UUID idempotencyKey,@AssertTrue boolean confirmed) {}
 @PostMapping("/care-circle/memberships/{id}/remote-sos") public IncidentService.IncidentView remote(Authentication a,@PathVariable UUID id,@Valid @RequestBody Remote body) { return service.remote(actor(a),id,body.idempotencyKey()); }
 public record Resolution(@NotBlank @Size(max=500) String reason) {}
 public record Location(@NotNull Double latitude,@NotNull Double longitude,@NotNull Double accuracy,@NotNull Instant observedAt) {
  IncidentRepository.Point point() { return new IncidentRepository.Point(latitude,longitude,accuracy,observedAt); }
  @Override public String toString() { return "Location[redacted]"; }
 }
 @PostMapping("/sos/requests") public IncidentService.RequestView start(Authentication a,@Valid @RequestBody Start body) { return service.start(actor(a),body.idempotencyKey(),body.pickupAddress()); }
 @GetMapping("/sos/requests") public List<IncidentService.RequestView> current(Authentication a) { return service.current(actor(a)); }
 @GetMapping("/sos/requests/{id}") public IncidentService.RequestView request(Authentication a,@PathVariable UUID id) { return service.request(actor(a),id); }
 @PostMapping("/sos/requests/{id}/cancel") @ResponseStatus(HttpStatus.NO_CONTENT) public void cancel(Authentication a,@PathVariable UUID id) { service.cancel(actor(a),id); }
 @GetMapping("/incidents") public List<IncidentService.IncidentView> list(Authentication a,@RequestParam(defaultValue="0") int page) { return service.list(actor(a),page); }
 @GetMapping("/incidents/{id}") public IncidentService.IncidentView view(Authentication a,@PathVariable UUID id) { return service.view(actor(a),id); }
 @GetMapping("/incidents/{id}/timeline") public List<IncidentRepository.Event> timeline(Authentication a,@PathVariable UUID id,@RequestParam(defaultValue="0") int page) { return service.timeline(actor(a),id,page); }
 @PostMapping("/location") @ResponseStatus(HttpStatus.NO_CONTENT) public void location(Authentication a,@Valid @RequestBody Location body) { service.location(actor(a),body.point()); }
 @DeleteMapping("/location") @ResponseStatus(HttpStatus.NO_CONTENT) public void clear(Authentication a) { service.clearLocation(actor(a)); }
 @PostMapping("/incidents/{id}/location") @ResponseStatus(HttpStatus.NO_CONTENT) public void location(Authentication a,@PathVariable UUID id,@Valid @RequestBody Location body) { service.incidentLocation(actor(a),id,body.point()); }
 @PostMapping("/incidents/{id}/resolve") @ResponseStatus(HttpStatus.NO_CONTENT) public void resolve(Authentication a,@PathVariable UUID id,@Valid @RequestBody Resolution body) { service.resolve(actor(a),id,body.reason()); }
 @GetMapping("/alerts") public List<IncidentService.AlertView> alerts(Authentication a,@RequestParam(defaultValue="0") int page){return service.alerts(actor(a),page);}
 @PostMapping("/alerts/{id}/accept") public IncidentService.IncidentView accept(Authentication a,@PathVariable UUID id){return service.accept(actor(a),id);}
 @PostMapping("/alerts/{id}/decline") @ResponseStatus(HttpStatus.NO_CONTENT) public void decline(Authentication a,@PathVariable UUID id){service.decline(actor(a),id);}
 @GetMapping("/preferences") public IncidentRepository.Preferences preferences(Authentication a){return service.preferences(actor(a));}
 @PatchMapping("/preferences") @ResponseStatus(HttpStatus.NO_CONTENT) public void preferences(Authentication a,@RequestBody IncidentRepository.Preferences p){service.preferences(actor(a),p);}
 @GetMapping("/incidents/{id}/ambulance-handoff") public IncidentService.AmbulanceHandoff ambulance(Authentication a,@PathVariable UUID id){return service.ambulance(actor(a),id);}
}
