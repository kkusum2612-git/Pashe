
import type { DoseRecord, ScheduledDose } from './types';

export interface ReminderPlan {
  timezone: string;
  doses: ScheduledDose[];
}

export interface DevicePlan extends ReminderPlan {
  savedAt: number;
}

export interface QueuedDose {
  record: DoseRecord;
  rejected?: boolean;
}

function key(account: string, entry: string) {
  return 'pashe:medicine:' + account + ':' + entry;
}

export function readDeviceValue<T>(account: string, entry: string): T | null {
  try {
    const value = localStorage.getItem(key(account, entry));
    return value ? JSON.parse(value) as T : null;
  } catch {
    return null;
  }
}

export function saveDeviceValue(account: string, entry: string, value: unknown) {
  localStorage.setItem(key(account, entry), JSON.stringify(value));
}

export function removeDeviceValue(account: string, entry: string) {
  localStorage.removeItem(key(account, entry));
}

export function saveQueuedDose(account: string, dose: QueuedDose) {
  saveDeviceValue(account, 'dose:' + dose.record.eventId, dose);
}

export function removeQueuedDose(account: string, id: string) {
  removeDeviceValue(account, 'dose:' + id);
}

export function readQueuedDoses(account: string): QueuedDose[] {
  const prefix = key(account, 'dose:');
  try {
    return Object.keys(localStorage)
      .filter(entry => entry.startsWith(prefix))
      .map(entry => readDeviceValue<QueuedDose>(account, entry.slice(key(account, '').length)))
      .filter((entry): entry is QueuedDose => Boolean(entry?.record?.eventId))
      .sort((a, b) => a.record.recordedAt.localeCompare(b.record.recordedAt));
  } catch {
    return [];
  }
}

export function scheduledId(record: DoseRecord) {
  return record.scheduleDate && record.slot ? [record.medicineId, record.scheduleDate, record.slot].join(':') : null;
}
