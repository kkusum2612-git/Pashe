
import {
  useCallback,
  useEffect,
  useState
} from 'react';

export function useBookingPolling<T>(
  loader: () => Promise<T>,
  enabled = true,
  intervalMs = 2000
) {

  const [data, setData] = useState<T | null>(null);

  const [error, setError] = useState<unknown>(null);

  const [lastUpdated, setLastUpdated] =
    useState<number | null>(null);

  const [revision, setRevision] = useState(0);

  const refresh = useCallback(() => {
    setRevision(value => value + 1);
  }, []);

  useEffect(() => {

    if (!enabled) return;

    let active = true;

    let timer: ReturnType<typeof setTimeout> | undefined;

    async function poll() {

      try {

        const result = await loader();

        if (!active) return;

        setData(result);
        setError(null);
        setLastUpdated(Date.now());

      } catch (cause) {

        if (active) {
          setError(cause);
        }

      } finally {

        if (active) {
          timer = setTimeout(
            () => void poll(),
            intervalMs
          );
        }
      }
    }

    void poll();

    return () => {
      active = false;

      if (timer !== undefined) {
        clearTimeout(timer);
      }
    };

  }, [loader, enabled, intervalMs, revision]);

  return {
    data,
    error,
    lastUpdated,
    loading: data === null && error === null && enabled,
    stale: !enabled || error !== null,
    refresh
  };
}
