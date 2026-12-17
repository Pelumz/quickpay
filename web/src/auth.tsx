import { createContext, ReactNode, useContext, useEffect, useState } from 'react';
import { get, getToken, S, setToken } from './api';

export type User = { id: number; email: string; name: string; role: 'ADMIN' | 'MERCHANT'; merchantId?: string; teamRole?: string; status: string };

const Ctx = createContext<{ user: User | null; ready: boolean; signIn: (token: string, u: User) => void; signOut: () => void }>(null!);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);
  useEffect(() => {
    const out = () => setUser(null);
    window.addEventListener('qp-logout', out);
    if (getToken()) {
      get<User>(`${S.auth}/auth/me`).then(setUser).catch(() => setToken(null)).finally(() => setReady(true));
    } else setReady(true);
    return () => window.removeEventListener('qp-logout', out);
  }, []);
  return (
    <Ctx.Provider
      value={{
        user,
        ready,
        signIn: (t, u) => {
          setToken(t);
          setUser(u);
        },
        signOut: () => {
          setToken(null);
          setUser(null);
        },
      }}
    >
      {children}
    </Ctx.Provider>
  );
}

export const useAuth = () => useContext(Ctx);
