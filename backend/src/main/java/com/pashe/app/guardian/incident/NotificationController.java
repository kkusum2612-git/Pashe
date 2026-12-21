package com.pashe.app.guardian.incident;
import java.time.Clock;
import java.util.*;
import com.pashe.app.shared.notifications.NotificationService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
@RestController
@RequestMapping("/api/v1/guardian/notifications")
public class NotificationController {
 private final NotificationService service;private final Clock clock;public NotificationController(NotificationService service,Clock clock){this.service=service;this.clock=clock;}
 @GetMapping public List<NotificationService.Notice> inbox(Authentication a,@RequestParam(defaultValue="0") int page){IncidentService.page(page);return service.inbox(UUID.fromString(a.getName()),page);}
 @PostMapping("/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT) public void read(Authentication a,@PathVariable UUID id){service.read(UUID.fromString(a.getName()),id,clock.instant());}
}
