
package com.pashe.app.medicine.tracking;

import com.pashe.app.medicine.medication.UserMedicine;
import com.pashe.app.medicine.medication.UserMedicineRepository;
import com.pashe.app.medicine.preferences.MedicinePreferences;
import com.pashe.app.medicine.preferences.MedicinePreferencesService;
import com.pashe.app.medicine.schedule.MedicineScheduleService;
import com.pashe.app.medicine.schedule.ScheduledDose;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static com.pashe.app.medicine.tracking.MedicineTrackingDtos.*;

@Service
public class MedicineTrackingService {
    private static final int LOW_STOCK_DAYS = 3;
    private static final BigDecimal STOCK_MAXIMUM = new BigDecimal("999999999.999999");

    private final MedicineTrackingRepository tracking;
    private final UserMedicineRepository medicines;
    private final MedicinePreferencesService preferences;
    private final MedicineScheduleService schedule;
    private final Clock clock;

    MedicineTrackingService(MedicineTrackingRepository tracking, UserMedicineRepository medicines,
                            MedicinePreferencesService preferences, MedicineScheduleService schedule, Clock clock) {
        this.tracking = tracking;
        this.medicines = medicines;
        this.preferences = preferences;
        this.schedule = schedule;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<DoseLog> history(UUID userId, LocalDate date) {
        return tracking.history(userId, date == null
            ? LocalDate.now(clock.withZone(zone(preferences.getPreferences(userId)))) : date);
    }

    @Transactional
    public DoseLog record(UUID userId, RecordDose request) {
        return recordFor(userId, userId, request);
    }

    @Transactional
    public DoseLog recordFor(UUID userId, UUID actor, RecordDose request) {
        UserMedicine medicine = lockMedicine(userId, request.medicineId());

        var existing = tracking.find(userId, request.eventId());
        if (existing.isPresent()) {
            return checkReplay(existing.get(), request);
        }
        if (request.slot() != null && request.scheduleDate() != null) {
            var previous = tracking.findScheduled(userId, request.medicineId(), request.scheduleDate(), request.slot());
            if (previous.isPresent()) {
                return checkReplay(previous.get(), request);
            }
        }

        Instant now = clock.instant();
        if (request.recordedAt().isAfter(now.plusSeconds(120))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dose timestamp is in the future");
        }
        if ((request.action() == Action.SKIPPED) != (request.skipReason() != null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a reason for a skipped dose");
        }

        var routine = preferences.getPreferences(userId);
        LocalDate recordedDate = request.recordedAt().atZone(zone(routine)).toLocalDate();
        OffsetDateTime scheduledAt = null;
        BigDecimal quantity = medicine.doseQuantity();
        LocalDate logDate = recordedDate;
        if (medicine.asNeeded()) {
            if (request.scheduleDate() != null || request.slot() != null || request.action() != Action.TAKEN
                    || !schedule.isMedicineOn(medicine, recordedDate, zone(routine))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid as-needed dose");
            }
        } else {
            var dose = resolveDose(request, medicine, routine, recordedDate);
            logDate = request.scheduleDate();
            scheduledAt = dose.scheduledAt();
            quantity = dose.quantity();
        }

        Outcome outcome = outcome(request, scheduledAt, tracking.graceMinutes(userId, medicine.id()));
        var log = new DoseLog(request.eventId(), medicine.id(), medicine.medicineName(), logDate,
            request.slot(), outcome, request.skipReason(), scheduledAt,
            request.recordedAt().atOffset(ZoneOffset.UTC), quantity, medicine.doseUnit(), actor);
        if (!tracking.insertLog(userId, log)) {
            return checkReplay(tracking.find(userId, request.eventId()).orElseThrow(), request);
        }
        if (request.skipReason() == SkipReason.RAN_OUT) {
            // A delayed stock-out report only describes stock before a later refill.
            if (!tracking.hasRefillAtOrAfter(userId, medicine.id(), log.recordedAt())) {
                tracking.updateStock(userId, medicine.id(), BigDecimal.ZERO);
            }
        } else if (outcome != Outcome.SKIPPED && medicine.remainingQuantity() != null) {
            tracking.updateStock(userId, medicine.id(), medicine.remainingQuantity().subtract(quantity).max(BigDecimal.ZERO));
        }
        return log;
    }

    @Transactional
    public Stock addStock(UUID userId, UUID medicineId, AddStock request) {
        var medicine = lockMedicine(userId, medicineId);
        BigDecimal remaining = medicine.remainingQuantity();
        Instant now = clock.instant();
        if ("ACTIVE".equals(medicine.status())
                && tracking.insertStock(userId, medicineId, request, now.atOffset(ZoneOffset.UTC))) {
            remaining = remaining == null ? request.quantity() : remaining.add(request.quantity());
            if (remaining.compareTo(STOCK_MAXIMUM) > 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity exceeds the supported limit");
            }
            tracking.updateStock(userId, medicineId, remaining);
        } else if (!tracking.sameStockAddition(userId, medicineId, request)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Refill could not be applied");
        }
        return stock(medicine, remaining, preferences.getPreferences(userId), now);
    }

    @Transactional(readOnly = true)
    public List<Stock> stock(UUID userId) {
        var routine = preferences.getPreferences(userId);
        Instant now = clock.instant();
        return medicines.findByUserId(userId).stream()
            .filter(medicine -> "ACTIVE".equals(medicine.status()) && medicine.remainingQuantity() != null)
            .map(medicine -> stock(medicine, medicine.remainingQuantity(), routine, now))
            .toList();
    }

    private Stock stock(UserMedicine medicine, BigDecimal remaining, MedicinePreferences routine, Instant now) {
        var zone = zone(routine);
        var today = now.atZone(zone).toLocalDate();
        boolean low = false;
        if (remaining != null && "ACTIVE".equals(medicine.status()) && !today.isBefore(medicine.startDate())) {
            if (medicine.asNeeded()) {
                low = schedule.isMedicineOn(medicine, today, zone) && remaining.signum() == 0;
            } else {
                var horizon = now.atZone(zone).plusDays(LOW_STOCK_DAYS).toInstant();
                BigDecimal needed = BigDecimal.ZERO;
                // A meal offset can move a dose into the previous or following local day.
                for (var date = today.minusDays(1); !date.isAfter(today.plusDays(LOW_STOCK_DAYS + 1)); date = date.plusDays(1)) {
                    for (var dose : schedule.getDosesForMedicine(medicine, routine, date)) {
                        if (dose.scheduledAt() != null && dose.scheduledAt().toInstant().isAfter(now)
                                && !dose.scheduledAt().toInstant().isAfter(horizon)) {
                            needed = needed.add(dose.quantity());
                        }
                    }
                }
                low = remaining.compareTo(needed) < 0;
            }
        }
        return new Stock(medicine.id(), remaining, low);
    }

    private ScheduledDose resolveDose(RecordDose request, UserMedicine medicine, MedicinePreferences routine,
                                      LocalDate recordedDate) {
        if (request.scheduleDate() == null || request.slot() == null
                || request.scheduleDate().isAfter(recordedDate.plusDays(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an existing scheduled dose");
        }
        return schedule.getDosesForMedicine(medicine, routine, request.scheduleDate()).stream()
            .filter(dose -> dose.slot().equals(request.slot().name()) && dose.scheduledAt() != null)
            .filter(dose -> !dose.scheduledAt().toLocalDate().isAfter(recordedDate))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dose is unavailable"));
    }

    private Outcome outcome(RecordDose request, OffsetDateTime scheduledAt, int graceMinutes) {
        if (request.action() == Action.SKIPPED) {
            return Outcome.SKIPPED;
        }
        return scheduledAt != null && request.recordedAt().isAfter(scheduledAt.toInstant().plus(Duration.ofMinutes(graceMinutes)))
            ? Outcome.TAKEN_LATE : Outcome.TAKEN;
    }

    private DoseLog checkReplay(DoseLog existing, RecordDose request) {
        if (!existing.medicineId().equals(request.medicineId()) || existing.slot() != request.slot()
                || (request.slot() != null && !existing.date().equals(request.scheduleDate()))
                || (existing.outcome() == Outcome.SKIPPED) != (request.action() == Action.SKIPPED)
                || existing.skipReason() != request.skipReason()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Dose already has a different recorded action");
        }
        return existing;
    }

    private UserMedicine lockMedicine(UUID userId, UUID medicineId) {
        return medicines.lockById(userId, medicineId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medicine record not found"));
    }

    private ZoneId zone(MedicinePreferences routine) {
        return ZoneId.of(routine.timezone());
    }
}
