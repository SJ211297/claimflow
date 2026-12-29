import { useCallback, useEffect, useState } from 'react';

import { get } from './api';

interface Loaded<T> {
  path: string;
  data?: T;
  error?: string;
}

/** 주소가 바뀌면 다시 조회한다. 늦게 도착한 이전 응답이 새 화면을 덮어쓰지 않게 버린다. */
export function useLoad<T>(path: string) {
  const [loaded, setLoaded] = useState<Loaded<T>>();
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let stale = false;
    get<T>(path).then(
      (data) => !stale && setLoaded({ path, data }),
      (e: Error) => !stale && setLoaded({ path, error: e.message }),
    );
    return () => {
      stale = true;
    };
  }, [path, version]);

  const current = loaded?.path === path ? loaded : undefined;
  return { data: current?.data, error: current?.error, reload: useCallback(() => setVersion((v) => v + 1), []) };
}
