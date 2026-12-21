
package com.pashe.app.medicine.pharmacy;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

import static com.pashe.app.medicine.pharmacy.PharmacyOperationsDtos.*;
import static org.junit.jupiter.api.Assertions.*;

class PharmacyHoursTests {
    private final List<WeeklyHour> friday = List.of(new WeeklyHour(5, LocalTime.of(19, 0), LocalTime.of(2, 0)));

    @Test
    void fridayOvernightHoursExtendIntoSaturdayInBangladesh() {
        var oneAm = OffsetDateTime.parse("2026-12-19T01:00:00+06:00");
        var twoAm = oneAm.plusHours(1);
        var open = PharmacyHours.at(friday, OverrideMode.NORMAL, null, oneAm.toInstant());
        assertTrue(open.open());
        assertEquals(twoAm, open.openUntil());
        assertFalse(PharmacyHours.at(friday, OverrideMode.NORMAL, null, twoAm.toInstant()).open());
    }

    @Test
    void overridesExpireAndRestoreWeeklyHours() {
        var tenPm = OffsetDateTime.parse("2026-12-18T22:00:00+06:00");
        var midnight = tenPm.plusHours(2);
        assertFalse(PharmacyHours.at(friday, OverrideMode.CLOSED, midnight, tenPm.toInstant()).open());
        assertTrue(PharmacyHours.at(friday, OverrideMode.CLOSED, midnight, midnight.toInstant()).open());

        var eightAm = OffsetDateTime.parse("2026-12-19T08:00:00+06:00");
        assertEquals(eightAm, PharmacyHours.nextMorning(tenPm.toInstant()));
        assertEquals(eightAm, PharmacyHours.at(friday, OverrideMode.LATE, eightAm, tenPm.toInstant()).openUntil());
        assertFalse(PharmacyHours.at(friday, OverrideMode.LATE, eightAm, eightAm.toInstant()).open());
    }
}
