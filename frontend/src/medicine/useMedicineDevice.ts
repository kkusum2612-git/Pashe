
import { useCallback, useEffect, useRef, useState } from 'react';
import { ApiError } from '../auth/api';
import { confirmMedicineSync, getReminderPlan, recordDose } from './api';
import type { DoseLog, DoseRecord } from './types';
import {
  readDeviceValue, readQueuedDoses, removeQueuedDose, saveDeviceValue, saveQueuedDose,
} from './medicineDeviceStore';
import type { DevicePlan } from './medicineDeviceStore';

export function useMedicineDevice(account: string | undefined, offline: boolean, revision: number,
                                  onSync: () => void) {
  const [plan, setPlan] = useState<DevicePlan | null>(() =>
    account ? readDeviceValue<DevicePlan>(account, 'plan') : null);
  const [queued, setQueued] = useState(() => account ? readQueuedDoses(account) : []);
  const [syncedDoses, setSyncedDoses] = useState<DoseLog[]>([]);
  const syncing = useRef(false);
  const lastReport = useRef(0);

  const refreshPlan = useCallback(async () => {
    if (!account || offline) return;
    const next = { ...await getReminderPlan(), savedAt: Date.now() };
    try {
      saveDeviceValue(account, 'plan', next);
    } catch {
      // The live plan still works when the browser declines device storage.
    }
    setPlan(next);
  }, [account, offline]);

  const flush = useCallback(async () => {
    if (!account || offline || syncing.current) return;
    syncing.current = true;
    const confirmed: DoseLog[] = [];
    try {
      for (const dose of readQueuedDoses(account)) {
        if (dose.rejected) continue;
        try {
          confirmed.push(await recordDose(dose.record));
          removeQueuedDose(account, dose.record.eventId);
        } catch (error) {
          if (error instanceof ApiError && [400, 404, 409, 422].includes(error.status)) {
            saveQueuedDose(account, { ...dose, rejected: true });
          } else {
            break;
          }
        }
      }
      const remaining = readQueuedDoses(account);
      setQueued(remaining);
      if (confirmed.length) {
        setSyncedDoses(previous => [...previous, ...confirmed]);
        onSync();
      }
      if (!remaining.length && document.visibilityState === 'visible' && Date.now() - lastReport.current >= 60_000) {
        await confirmMedicineSync(account);
        lastReport.current = Date.now();
      }
    } finally {
      syncing.current = false;
    }
  }, [account, offline, onSync]);

  useEffect(() => {
    const timer = window.setTimeout(() => { void refreshPlan().catch(() => {}); }, 0);
    return () => window.clearTimeout(timer);
  }, [refreshPlan, revision]);

  useEffect(() => {
    if (!account || offline) return;
    const sync = () => { void flush().catch(() => {}); };
    const resume = () => {
      sync();
      void refreshPlan().catch(() => {});
    };
    const timer = window.setInterval(resume, 60_000);
    window.addEventListener('focus', resume);
    document.addEventListener('visibilitychange', resume);
    window.addEventListener('storage', resume);
    sync();
    return () => {
      window.clearInterval(timer);
      window.removeEventListener('focus', resume);
      document.removeEventListener('visibilitychange', resume);
      window.removeEventListener('storage', resume);
    };
  }, [account, offline, flush, refreshPlan]);

  async function submit(record: DoseRecord): Promise<DoseLog | null> {
    if (!account) return recordDose(record);
    try {
      saveQueuedDose(account, { record });
    } catch {
      if (offline) throw new Error('Offline storage is unavailable');
      return recordDose(record);
    }
    setQueued(readQueuedDoses(account));
    if (!offline) await flush().catch(() => {});
    return null;
  }

  function dismiss(id: string) {
    if (!account) return;
    removeQueuedDose(account, id);
    setQueued(readQueuedDoses(account));
  }

  return { plan, queued, syncedDoses, submit, dismiss };
}
