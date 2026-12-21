
import { useEffect, useCallback, useRef, useState } from 'react';

export function useUrgentPolling<T extends { id: string }>(read: () => Promise<T[]>, offline: boolean) {
  const [items, setItems] = useState<T[]>([]);
  const [failed, setFailed] = useState(false);
  const generation = useRef(0);

  const refresh = useCallback(async () => {
    if (offline) return;
    const token = ++generation.current;
    try {
      const rows = await read();
      if (token === generation.current) {
        setItems(rows);
        setFailed(false);
      }
    } catch {
      if (token === generation.current) setFailed(true);
    }
  }, [read, offline]);

  useEffect(() => {
    if (offline) return;
    const activeGeneration = generation;
    const run = () => { void refresh(); };
    const initial = window.setTimeout(run, 0);
    const timer = window.setInterval(run, 5000);
    return () => {
      window.clearTimeout(initial);
      window.clearInterval(timer);
      activeGeneration.current++;
    };
  }, [refresh, offline]);

  function update(row: T) {
    generation.current++;
    setItems(previous => previous.some(item => item.id === row.id)
      ? previous.map(item => item.id === row.id ? row : item) : [row, ...previous]);
  }

  return { items, failed, update, refresh };
}
