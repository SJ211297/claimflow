import { createContext, type ReactNode, useContext, useEffect, useState } from 'react';

import * as api from './api';

interface Auth {
  /** undefined는 확인 중, null은 로그인하지 않은 상태다. */
  user: api.LoginUser | null | undefined;
  login: (username: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<Auth | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<Auth['user']>(undefined);

  useEffect(() => {
    // 어느 화면에서든 세션이 끝나면 로그인 화면으로 돌아간다.
    api.setSessionExpiredHandler(() => setUser(null));
    api.fetchMe().then(setUser, () => setUser(null));
  }, []);

  const auth: Auth = {
    user,
    login: async (username, password) => setUser(await api.login(username, password)),
    logout: async () => {
      await api.logout();
      setUser(null);
    },
  };
  return <AuthContext value={auth}>{children}</AuthContext>;
}

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (!auth) {
    throw new Error('AuthProvider 안에서만 쓸 수 있습니다.');
  }
  return auth;
}
