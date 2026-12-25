import { useCallback, useEffect, useRef, useState } from 'react';

interface Options<T> { /** Silently re-fetch every `interval` ms while this returns true (e.g. resources still processing). */ refetchWhen?: (d: T) => boolean; interval?: number; enabled?: boolean }

export function useAsync<T>(fn: (signal: AbortSignal) => Promise<T>, deps: unknown[], opts: Options<T> = {}) {
  const { refetchWhen, interval = 4000, enabled = true } = opts;
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(enabled);
  const [tick, setTick] = useState(0);
  const fnRef = useRef(fn); fnRef.current = fn;
  const whenRef = useRef(refetchWhen); whenRef.current = refetchWhen;
  const silent = useRef(false);

  useEffect(() => {
    if (!enabled) { setLoading(false); return; }
    const ctrl = new AbortController(); let timer: ReturnType<typeof setTimeout> | undefined;
    if (!silent.current) setLoading(true);
    fnRef.current(ctrl.signal)
      .then((d) => {
        if (ctrl.signal.aborted) return;
        setData(d); setError(null); setLoading(false); silent.current = false;
        if (whenRef.current?.(d)) timer = setTimeout(() => { silent.current = true; setTick((t) => t + 1); }, interval);
      })
      .catch((e) => { if (ctrl.signal.aborted) return; setError(e); setLoading(false); silent.current = false; });
    return () => { ctrl.abort(); if (timer) clearTimeout(timer); };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, tick, enabled, interval]);

  const reload = useCallback(() => { silent.current = false; setTick((t) => t + 1); }, []);
  return { data, error, loading, reload, setData };
}

export function useDebounced<T>(value: T, ms = 350): T {
  const [v, setV] = useState(value);
  useEffect(() => { const t = setTimeout(() => setV(value), ms); return () => clearTimeout(t); }, [value, ms]);
  return v;
}
