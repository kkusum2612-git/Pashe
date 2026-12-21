
package com.pashe.app.medicine.tracking;

import com.pashe.app.guardian.carecircle.CareCircleRepository;
import com.pashe.app.medicine.medication.UserMedicineRepository;
import com.pashe.app.medicine.preferences.MedicinePreferencesService;
import com.pashe.app.medicine.schedule.MedicineScheduleRules.Slot;
import com.pashe.app.medicine.schedule.MedicineScheduleService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.tracking.MedicineCircleDtos.*;
import static com.pashe.app.medicine.tracking.MedicineTrackingDtos.*;

@Service
class MedicineCircleService {
    private final MedicineCircleRepository circle;
    private final CareCircleRepository memberships;
    private final MedicineTrackingRepository tracking;
    private final MedicineTrackingService trackingService;
    private final UserMedicineRepository medicines;
    private final MedicinePreferencesService preferences;
    private final MedicineScheduleService schedule;
    private final Clock clock;

    MedicineCircleService(MedicineCircleRepository circle, CareCircleRepository memberships,
                          MedicineTrackingRepository tracking, MedicineTrackingService trackingService,
                          UserMedicineRepository medicines, MedicinePreferencesService preferences,
                          MedicineScheduleService schedule, Clock clock) {
        this.circle = circle;
        this.memberships = memberships;
        this.tracking = tracking;
        this.trackingService = trackingService;
        this.medicines = medicines;
        this.preferences = preferences;
        this.schedule = schedule;
        this.clock = clock;
    }

    public List<Permission> permissions(UUID actor) {
        return circle.permissions(actor);
    }

    @Transactional
    public void changePermission(UUID actor, UUID membershipId, boolean enabled) {
        var membership = memberships.find(membershipId).orElseThrow(this::notFound);
        memberships.lock(membership.careRecipientId());
        var permission = circle.permissions(actor).stream().filter(item -> item.membershipId().equals(membershipId))
            .findFirst().orElseThrow(this::notFound);
        circle.changePermission(membershipId, permission.owner(), enabled, clock.instant());
    }

    public List<Alert> inbox(UUID actor) {
        return circle.inbox(actor);
    }

    @Transactional
    public void markChecking(UUID actor, UUID id) {
        var alert = lockedAlert(actor, id);
        if (!alert.resolved()) {
            circle.assign(id, actor);
        }
    }

    @Transactional
    public void markGiven(UUID actor, UUID id) {
        var alert = lockedAlert(actor, id);
        if (!alert.resolved()) {
            trackingService.recordFor(alert.ownerId(), actor,
                new RecordDose(id, alert.medicineId(), alert.date(), alert.slot(), Action.TAKEN, null, clock.instant()));
        }
    }

    public void confirmSync(UUID userId) {
        circle.confirmSync(userId, clock.instant());
    }

    @Transactional
    public void scan(UUID userId) {
        memberships.lock(userId);
        var now = clock.instant();
        var routine = preferences.getPreferences(userId);
        var today = now.atZone(ZoneId.of(routine.timezone())).toLocalDate();
        var lastSync = circle.lastConfirmedSync(userId);
        for (var candidate : medicines.findByUserId(userId)) {
            if (!candidate.critical() || candidate.asNeeded()) {
                continue;
            }
            // Serialize with patient logging and configuration changes for this medicine.
            var medicine = medicines.lockById(userId, candidate.id()).orElse(null);
            if (medicine == null) {
                continue;
            }
            int grace = tracking.graceMinutes(userId, medicine.id());
            for (var date = today.minusDays(2); !date.isAfter(today.plusDays(1)); date = date.plusDays(1)) {
                for (var dose : schedule.getDosesForMedicine(medicine, routine, date)) {
                    var scheduled = dose.scheduledAt();
                    if (scheduled == null || scheduled.toInstant().plus(Duration.ofMinutes(grace)).isAfter(now)
                            || scheduled.toInstant().isBefore(now.minus(Duration.ofDays(1)))
                            || !circle.sharedBefore(userId, scheduled)
                            || tracking.findScheduled(userId, medicine.id(), date, Slot.valueOf(dose.slot())).isPresent()) {
                        continue;
                    }
                    Detection detection = lastSync.filter(sync -> sync.isAfter(scheduled)).isPresent()
                        ? Detection.MISSED : Detection.UNKNOWN;
                    circle.insertAlert(userId, medicine.id(), date, dose.slot(), scheduled, now, detection);
                }
            }
        }
    }

    private Alert lockedAlert(UUID actor, UUID id) {
        var initial = circle.find(actor, id).orElseThrow(this::notFound);
        memberships.lock(initial.ownerId());
        return circle.find(actor, id).orElseThrow(this::notFound);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
}
