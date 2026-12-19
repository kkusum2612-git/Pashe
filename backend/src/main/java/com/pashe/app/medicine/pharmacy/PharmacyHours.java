
package com.pashe.app.medicine.pharmacy;

import java.time.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.pashe.app.medicine.pharmacy.PharmacyOperationsDtos.*;

final class PharmacyHours {
    private static final ZoneId BANGLADESH = ZoneId.of("Asia/Dhaka");

    private PharmacyHours() {}

    static Opening at(List<WeeklyHour> hours, OverrideMode mode, OffsetDateTime until, Instant now) {
        if (mode == OverrideMode.CLOSED && (until == null || until.toInstant().isAfter(now))) {
            return new Opening(false, null, until);
        }

        var today = now.atZone(BANGLADESH).toLocalDate();
        var windows = new ArrayList<Window>();
        for (var date = today.minusDays(1); !date.isAfter(today.plusDays(7)); date = date.plusDays(1)) {
            for (var hoursOfDay : hours) {
                if (hoursOfDay.weekday() != date.getDayOfWeek().getValue()) continue;
                var endDate = hoursOfDay.closesAt().isAfter(hoursOfDay.opensAt()) ? date : date.plusDays(1);
                windows.add(new Window(when(date, hoursOfDay.opensAt()), when(endDate, hoursOfDay.closesAt())));
            }
        }
        if (mode == OverrideMode.LATE && until != null && until.toInstant().isAfter(now)) {
            windows.add(new Window(now.atZone(BANGLADESH).toOffsetDateTime(), until));
        }

        windows.sort(Comparator.comparing(Window::start));
        OffsetDateTime openUntil = null;
        for (var window : windows) {
            if (!window.end().toInstant().isAfter(now)) continue;
            if (openUntil != null) {
                if (window.start().isAfter(openUntil)) break;
                if (window.end().isAfter(openUntil)) openUntil = window.end();
            } else if (window.start().toInstant().isAfter(now)) {
                return new Opening(false, null, window.start());
            } else {
                openUntil = window.end();
            }
        }
        return new Opening(openUntil != null, openUntil, null);
    }

    static OffsetDateTime nextMorning(Instant instant) {
        var local = instant.atZone(BANGLADESH);
        var atEight = when(local.toLocalDate(), LocalTime.of(8, 0));
        return atEight.toInstant().isAfter(instant) ? atEight : atEight.plusDays(1);
    }

    private static OffsetDateTime when(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(BANGLADESH).toOffsetDateTime();
    }

    private record Window(OffsetDateTime start, OffsetDateTime end) {}
}
