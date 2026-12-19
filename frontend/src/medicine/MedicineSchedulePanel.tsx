import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { fastingConflictText } from './MedicinePreviewPanel';
import { DoseActions, MedicineTrackingPanel } from './MedicineTracking';
import { useMedicineTracking } from './useMedicineTracking';
import { useMedicineDevice } from './useMedicineDevice';
import { scheduledId } from './medicineDeviceStore';
import MedicineReminderPanel from './MedicineReminderPanel';

import {
  getPreferences,
  savePreferences,
  getSchedule,
} from './api';

import type {
  MedicinePreferences,
  ScheduledDose,
  UserMedicine,
} from './types';

interface Props {
  account?: string;
  offline: boolean;
  revision: number;
  onTimezone: (timezone: string) => void;
  medicines: UserMedicine[];
  onStockChanged: () => void;
}

export default function MedicineSchedulePanel({
  account,
  offline,
  revision,
  onTimezone,
  medicines,
  onStockChanged,
}: Props) {

  const [preferences, setPreferences] =
    useState<MedicinePreferences | null>(null);

  const [schedule, setSchedule] =
    useState<ScheduledDose[]>([]);

  const [date, setDate] = useState('');
  const [trackingRevision, setTrackingRevision] = useState(0);
  const [now, setNow] = useState(() => Date.now());
  const [refresh, setRefresh] = useState(0);
  const refreshTracking = useCallback(() => {
    setTrackingRevision(previous => previous + 1);
    onStockChanged();
  }, [onStockChanged]);
  const device = useMedicineDevice(account, offline, revision + trackingRevision + refresh, refreshTracking);
  const timezone = preferences?.timezone || device.plan?.timezone || 'Asia/Dhaka';
  const today = new Date(now).toLocaleDateString('sv-SE', { timeZone: timezone });
  const trackingDate = date || today;
  const tracking = useMedicineTracking(trackingDate, offline, revision + trackingRevision);
  const activeSchedule = offline && device.plan
    ? device.plan.doses.filter(dose => dose.scheduleDate === trackingDate)
    : schedule;

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, []);

  const [busy, setBusy] = useState(false);
  const [ramadanEnabled, setRamadanEnabled] = useState(false);

  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  useEffect(() => {
    if (offline) return;

    let active = true;

    getPreferences()
      .then(data => {
        if (active) {
          setPreferences(data);
          setRamadanEnabled(Boolean(data.ramadan));
          onTimezone(data.timezone);
        }
      })
      .catch(() => {
        if (active) {
          setError('Unable to load meal-time preferences.');
        }
      });

    return () => {
      active = false;
    };
  }, [offline, onTimezone]);

  useEffect(() => {
    if (offline) return;

    let active = true;

    getSchedule(trackingDate)
      .then(data => {
        if (active) setSchedule(data);
      })
      .catch(() => {
        if (active) {
          setError('Unable to load medicine schedule.');
        }
      });

    return () => {
      active = false;
    };
  }, [offline, trackingDate, revision, refresh]);

  async function handleSave(
    event: FormEvent<HTMLFormElement>
  ) {
    event.preventDefault();

    const form = new FormData(event.currentTarget);

    const data: MedicinePreferences = {
      breakfastTime: String(form.get('breakfastTime')),
      lunchTime: String(form.get('lunchTime')),
      dinnerTime: String(form.get('dinnerTime')),
      bedtime: String(form.get('bedtime')),
      timezone: preferences?.timezone || 'Asia/Dhaka',
      ramadan: ramadanEnabled ? {
        startDate: String(form.get('ramadanStart')),
        endDate: String(form.get('ramadanEnd')),
        sehriTime: String(form.get('sehriTime')),
        iftarTime: String(form.get('iftarTime')),
      } : null,
    };

    setBusy(true);
    setError('');
    setNotice('');

    try {
      const saved = await savePreferences(data);

      setPreferences(saved);
      setRefresh(previous => previous + 1);
      setNotice('Preferences saved. Schedule updated.');
    } catch {
      setError('Unable to save preferences.');
    } finally {
      setBusy(false);
    }
  }

  function formatTime(value: string) {
    return new Date(value).toLocaleString('en-GB', {
      timeZone: preferences?.timezone || 'Asia/Dhaka',
      day: 'numeric',
      month: 'short',
      hour: 'numeric',
      minute: '2-digit',
      hour12: true,
    });
  }

  return (
    <>
      {error && (
        <p className="auth-alert" role="alert">
          {error}
        </p>
      )}

      {notice && (
        <p className="auth-success" role="status">
          {notice}
        </p>
      )}

      <section className="medicine-panel">
        <h2>Daily routine</h2>

        <p>
          Configure your meal times to personalize
          your medicine schedule.
        </p>

        {preferences && (
          <form onSubmit={handleSave}>
            <fieldset disabled={busy || offline}>

              <div className="medicine-fields">

                <label className="auth-field">
                  Breakfast
                  <input
                    type="time"
                    name="breakfastTime"
                    defaultValue={
                      preferences.breakfastTime.slice(0, 5)
                    }
                    required
                  />
                </label>

                <label className="auth-field">
                  Lunch
                  <input
                    type="time"
                    name="lunchTime"
                    defaultValue={
                      preferences.lunchTime.slice(0, 5)
                    }
                    required
                  />
                </label>

                <label className="auth-field">
                  Dinner
                  <input
                    type="time"
                    name="dinnerTime"
                    defaultValue={
                      preferences.dinnerTime.slice(0, 5)
                    }
                    required
                  />
                </label>

                <label className="auth-field">
                  Bedtime
                  <input
                    type="time"
                    name="bedtime"
                    defaultValue={
                      preferences.bedtime.slice(0, 5)
                    }
                    required
                  />
                </label>

              </div>

              <p>Timezone: {preferences.timezone}</p>

              <label className="medicine-checkbox">
                <input type="checkbox" checked={ramadanEnabled}
                  onChange={event => setRamadanEnabled(event.target.checked)} />
                Use Ramadan schedule for a date range
              </label>
              {ramadanEnabled && (
                <div className="medicine-fields">
                  <label className="auth-field">First fasting date
                    <input type="date" name="ramadanStart" defaultValue={preferences.ramadan?.startDate} required />
                  </label>
                  <label className="auth-field">Last fasting date
                    <input type="date" name="ramadanEnd" defaultValue={preferences.ramadan?.endDate} required />
                  </label>
                  <label className="auth-field">Sehri
                    <input type="time" name="sehriTime" defaultValue={preferences.ramadan?.sehriTime} required />
                  </label>
                  <label className="auth-field">Iftar
                    <input type="time" name="iftarTime" defaultValue={preferences.ramadan?.iftarTime} required />
                  </label>
                </div>
              )}

              <button type="submit" className="auth-primary">
                Save routine
              </button>

            </fieldset>
          </form>
        )}
      </section>

      {account && <MedicineReminderPanel account={account} now={now} plan={device.plan}
        queued={device.queued} syncedDoses={device.syncedDoses} submit={device.submit} onSaved={refreshTracking} />}
      {device.queued.length > 0 && <section className="medicine-panel">
        <h2>Dose sync</h2>
        <p role="status">{device.queued.filter(item => !item.rejected).length} waiting to sync</p>
        {device.queued.filter(item => item.rejected).map(item => (
          <p role="alert" key={item.record.eventId}>
            A dose entry could not be synced. Check the schedule and dose history.
            <button type="button" onClick={() => device.dismiss(item.record.eventId)}>Dismiss this entry</button>
          </p>
        ))}
      </section>}

      <section className="medicine-panel">
        <h2>Daily medicine schedule</h2>
        {tracking.error && <p role="alert" className="auth-alert">Unable to load dose history or refill status.</p>}

        <label className="auth-field">
          Schedule date (blank means today)
          <input
            type="date"
            value={date}
            onChange={event => setDate(event.target.value)}
            disabled={offline && !device.plan}
          />
        </label>

        {!offline && activeSchedule.length === 0 && (
          <p>No scheduled doses for this date.</p>
        )}

        {offline && (
          <p>Offline — schedule may not be up to date.</p>
        )}

        {activeSchedule.map(dose => (
          <article
            className="medicine-item"
            key={dose.doseId}
          >
            <h3>{dose.medicineName}</h3>

            {dose.scheduledAt && <strong>{formatTime(dose.scheduledAt)}</strong>}
            {dose.fastingConflict && <p className="medicine-warning">{fastingConflictText}</p>}

            <p>
              {dose.quantity} {dose.unit}
            </p>

            <p>Slot: {dose.slot}</p>

            {dose.critical && (
              <p>Critical medicine</p>
            )}
            <DoseActions dose={dose} disabled={offline ? !account : tracking.logs === null}
              available={Boolean(dose.scheduledAt && Date.parse(dose.scheduledAt) <= now)}
              pending={device.queued.some(item => !item.rejected && scheduledId(item.record) === dose.doseId)}
              log={(tracking.logs ?? []).concat(device.syncedDoses).find(log => log.date === dose.scheduleDate
                && log.medicineId === dose.userMedicineId && log.slot === dose.slot)}
              submit={account ? device.submit : undefined} onSaved={refreshTracking} />
          </article>
        ))}
      </section>
      <MedicineTrackingPanel medicines={medicines} stocks={tracking.stocks} logs={tracking.logs}
        timezone={timezone} today={today} offline={offline} submit={account ? device.submit : undefined}
        onSaved={refreshTracking} />
    </>
  );
}