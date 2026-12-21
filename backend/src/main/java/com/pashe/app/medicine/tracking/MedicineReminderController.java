
package com.pashe.app.medicine.tracking;

import com.pashe.app.medicine.medication.UserMedicineRepository;
import com.pashe.app.medicine.preferences.MedicinePreferencesService;
import com.pashe.app.medicine.schedule.MedicineScheduleService;
import com.pashe.app.medicine.schedule.ScheduledDose;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/medicine/tracking")
class MedicineReminderController {
    private final MedicineTrackingRepository tracking;
    private final UserMedicineRepository medicines;
    private final MedicinePreferencesService preferences;
    private final MedicineScheduleService schedule;
    private final MedicineCircleService circle;
    private final Clock clock;

    MedicineReminderController(MedicineTrackingRepository tracking, UserMedicineRepository medicines,
                               MedicinePreferencesService preferences, MedicineScheduleService schedule,
                               MedicineCircleService circle, Clock clock) {
        this.tracking = tracking;
        this.medicines = medicines;
        this.preferences = preferences;
        this.schedule = schedule;
        this.circle = circle;
        this.clock = clock;
    }

    record Plan(String timezone, List<ScheduledDose> doses) {}
    record Grace(@NotNull @Min(30) @Max(180) Integer minutes) {}
    record Presence(@NotNull UUID account) {}

    @GetMapping("/reminders")
    Plan plan(Principal principal) {
        var user = id(principal);
        var routine = preferences.getPreferences(user);
        var zone = ZoneId.of(routine.timezone());
        var today = LocalDate.now(clock.withZone(zone));
        var first = today.minusDays(1);
        var last = today.plusDays(7);
        var records = medicines.findByUserId(user);
        var logged = tracking.scheduledHistory(user, first, last).stream()
            .map(log -> log.medicineId() + ":" + log.date() + ":" + log.slot())
            .collect(Collectors.toSet());
        var doses = new ArrayList<ScheduledDose>();
        for (var date = first; !date.isAfter(last); date = date.plusDays(1)) {
            for (var record : records) {
                for (var dose : schedule.getDosesForMedicine(record, routine, date)) {
                    if (dose.scheduledAt() != null && !logged.contains(dose.doseId())) {
                        var localDate = dose.scheduledAt().atZoneSameInstant(zone).toLocalDate();
                        if (!localDate.isBefore(today) && localDate.isBefore(today.plusDays(7))) {
                            doses.add(dose);
                        }
                    }
                }
            }
        }
        return new Plan(routine.timezone(), doses);
    }

    @PostMapping("/sync-presence")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void syncPresence(Principal principal, @Valid @RequestBody Presence request) {
        var account = id(principal);
        if (!account.equals(request.account())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        circle.confirmSync(account);
    }

    @GetMapping("/stock/{medicineId}/grace")
    Grace grace(Principal principal, @PathVariable UUID medicineId) {
        var user = id(principal);
        medicines.findById(user, medicineId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new Grace(tracking.graceMinutes(user, medicineId));
    }

    @PutMapping("/stock/{medicineId}/grace")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void grace(Principal principal, @PathVariable UUID medicineId, @Valid @RequestBody Grace request) {
        if (!tracking.saveGrace(id(principal), medicineId, request.minutes())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private UUID id(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
