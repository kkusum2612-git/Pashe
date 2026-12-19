
import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { DoseLog, DoseRecord, ScheduledDose } from './types';
import { DoseActions } from './MedicineTracking';
import { readDeviceValue, saveDeviceValue, scheduledId } from './medicineDeviceStore';
import type { DevicePlan, QueuedDose } from './medicineDeviceStore';

const minute = 60_000;

interface ReminderOptions {
  notifications: boolean;
  quietStart: string;
  quietEnd: string;
}

interface Delivery {
  notifiedAt: number;
  count: number;
  snoozedUntil: number;
  snoozes: number;
}

interface ReminderGroup {
  id: string;
  at: number;
  doses: ScheduledDose[];
}

const defaults: ReminderOptions = { notifications: false, quietStart: '', quietEnd: '' };
const unused: Delivery = { notifiedAt: 0, count: 0, snoozedUntil: 0, snoozes: 0 };

function inQuietHours(now: number, timezone: string, options: ReminderOptions) {
  const { quietStart, quietEnd } = options;
  if (!quietStart || !quietEnd || quietStart === quietEnd) return false;
  const local = new Date(now).toLocaleTimeString('en-GB', {
    timeZone: timezone, hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  });
  return quietStart < quietEnd
    ? local >= quietStart && local < quietEnd
    : local >= quietStart || local < quietEnd;
}

function getGroups(plan: DevicePlan | null, now: number, hidden: Set<string>, quiet: boolean) {
  const groups = new Map<string, ReminderGroup>();
  for (const dose of plan?.doses ?? []) {
    if (!dose.scheduledAt || hidden.has(dose.doseId) || (quiet && !dose.critical)) continue;
    const at = Date.parse(dose.scheduledAt);
    if (at > now || at < now - 180 * minute) continue;
    const id = dose.slot + ':' + Math.floor(at / minute);
    const group = groups.get(id) ?? { id, at, doses: [] };
    group.doses.push(dose);
    groups.set(id, group);
  }
  return [...groups.values()].sort((a, b) => a.at - b.at);
}

async function showNotification(group: ReminderGroup) {
  const options = {
    body: 'Open Pashe to review your scheduled doses.',
    tag: 'pashe-medicine-' + group.id,
  };
  const worker = await navigator.serviceWorker?.getRegistration();
  if (worker) await worker.showNotification('Medicine reminder', options);
  else new Notification('Medicine reminder', options);
}

export default function MedicineReminderPanel({ account, now, plan, queued, syncedDoses, submit, onSaved }: {
  account: string;
  now: number;
  plan: DevicePlan | null;
  queued: QueuedDose[];
  syncedDoses: DoseLog[];
  submit: (data: DoseRecord) => Promise<DoseLog | null>;
  onSaved: () => void;
}) {
  const [options, setOptions] = useState(() => readDeviceValue<ReminderOptions>(account, 'reminders') ?? defaults);
  const [delivery, setDelivery] = useState(() => readDeviceValue<Record<string, Delivery>>(account, 'reminder-delivery') ?? {});
  const lastDelivery = useRef(delivery);
  const [error, setError] = useState('');
  const hidden = new Set([
    ...queued.filter(item => !item.rejected).map(item => scheduledId(item.record)),
    ...syncedDoses.map(log => log.medicineId + ':' + log.date + ':' + log.slot),
  ].filter((value): value is string => value !== null));
  const quiet = inQuietHours(now, plan?.timezone ?? 'Asia/Dhaka', options);
  const groups = getGroups(plan, now, hidden, quiet);
  const displayed = groups.filter(group => (delivery[group.id]?.snoozedUntil ?? 0) <= now);

  useEffect(() => {
    if (!options.notifications || typeof Notification === 'undefined' || Notification.permission !== 'granted') return;
    for (const group of displayed) {
      const previous = lastDelivery.current[group.id] ?? unused;
      const maxNotifications = previous.snoozes + 2;
      if (previous.count >= maxNotifications
          || (previous.notifiedAt && now - previous.notifiedAt < 15 * minute && !previous.snoozedUntil)) continue;
      const next = { ...previous, count: previous.count + 1, notifiedAt: now, snoozedUntil: 0 };
      const retained = Object.fromEntries(Object.entries(lastDelivery.current)
        .filter(([, item]) => item.notifiedAt > now - 24 * 60 * minute || item.snoozedUntil > now));
      lastDelivery.current = { ...retained, [group.id]: next };
      try {
        saveDeviceValue(account, 'reminder-delivery', lastDelivery.current);
      } catch {
        // Deduplicate during this session if persistent storage is unavailable.
      }
      void showNotification(group).catch(() => {});
    }
  }, [account, displayed, now, options.notifications]);

  function snooze(group: ReminderGroup) {
    const previous = lastDelivery.current[group.id] ?? unused;
    if (previous.snoozes >= 3) return;
    const next = { ...previous, snoozedUntil: now + 10 * minute, snoozes: previous.snoozes + 1 };
    lastDelivery.current = { ...lastDelivery.current, [group.id]: next };
    setDelivery(lastDelivery.current);
    try {
      saveDeviceValue(account, 'reminder-delivery', lastDelivery.current);
    } catch {
      // The snooze remains active until this page is closed.
    }
  }

  async function update(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    const data = new FormData(event.currentTarget);
    const wantsNotifications = data.get('notifications') === 'on';
    let notifications = false;
    if (wantsNotifications) {
      try {
        notifications = typeof Notification !== 'undefined' && await Notification.requestPermission() === 'granted';
      } catch {
        notifications = false;
      }
      if (!notifications) setError('Browser notifications are unavailable. Reminders will appear in Medicine Care.');
    }
    const next = { notifications, quietStart: String(data.get('quietStart') ?? ''),
      quietEnd: String(data.get('quietEnd') ?? '') };
    setOptions(next);
    try {
      saveDeviceValue(account, 'reminders', next);
    } catch {
      setError('The browser could not save your preferences to this device.');
    }
  }

  return (
    <section className="medicine-panel">
      <h2>Reminders</h2>
      <p>Reminders run while Medicine Care is open on this device.</p>
      <details>
        <summary>Reminder settings</summary>
        <form onSubmit={event => void update(event)}>
          <label className="medicine-checkbox">
            <input type="checkbox" name="notifications" key={String(options.notifications)}
              defaultChecked={options.notifications} />
            Browser notifications
          </label>
          <div className="medicine-fields">
            <label className="auth-field">Quiet hours start <input type="time" name="quietStart" defaultValue={options.quietStart} /></label>
            <label className="auth-field">Quiet hours end <input type="time" name="quietEnd" defaultValue={options.quietEnd} /></label>
          </div>
          <button type="submit">Save reminder settings</button>
        </form>
      </details>
      {error && <p role="alert">{error}</p>}
      {displayed.map(group => (
        <article key={group.id} className="medicine-item">
          <h3>{new Date(group.at).toLocaleTimeString(undefined, {
            timeZone: plan?.timezone, hour: 'numeric', minute: '2-digit',
          })}</h3>
          {group.doses.map(dose => (
            <div key={dose.doseId}>
              <p>{dose.medicineName} · {dose.quantity} {dose.unit} · {dose.mealTiming.toLowerCase().replaceAll('_', ' ')}</p>
              <DoseActions dose={dose} available disabled={false} submit={submit} onSaved={onSaved} />
            </div>
          ))}
          <button type="button" disabled={(delivery[group.id]?.snoozes ?? 0) >= 3}
            onClick={() => snooze(group)}>Snooze 10 minutes</button>
        </article>
      ))}
    </section>
  );
}
