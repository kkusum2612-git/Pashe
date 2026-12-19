
import { useEffect, useState } from 'react';
import { getDoseLogs, getMedicineStocks } from './api';
import type { DoseLog, MedicineStock } from './types';

export function useMedicineTracking(date: string, offline: boolean, revision: number) {
  const [history, setHistory] = useState<{ date: string; logs: DoseLog[] } | null>(null);
  const [stocks, setStocks] = useState<MedicineStock[]>([]);
  const [error, setError] = useState(false);

  useEffect(() => {
    if (offline) return;
    let active = true;
    Promise.all([getDoseLogs(date), getMedicineStocks()])
      .then(([logs, currentStocks]) => {
        if (active) {
          setHistory({ date, logs });
          setStocks(currentStocks);
          setError(false);
        }
      })
      .catch(() => { if (active) setError(true); });
    return () => { active = false; };
  }, [date, offline, revision]);

  return { logs: history?.date === date ? history.logs : null, stocks, error };
}
