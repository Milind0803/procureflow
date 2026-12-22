import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { post, refreshSession, setToken, type Role, type Session, type User } from "./api";

type AuthState = {
  user: User | null;
  has: (...roles: Role[]) => boolean;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  setUser: (u: User) => void;
};

const Ctx = createContext<AuthState>(null!);
export const useAuth = () => useContext(Ctx);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    refreshSession().then((s) => setUser(s.user)).catch(() => undefined).finally(() => setReady(true));
  }, []);

  const value: AuthState = {
    user,
    setUser,
    has: (...roles) => !!user && roles.some((r) => user.roles.includes(r)),
    login: async (email, password) => {
      const s = await post<Session>("/auth/login", { email, password });
      setToken(s.accessToken);
      setUser(s.user);
    },
    logout: async () => {
      await post("/auth/logout").catch(() => undefined);
      setToken(null);
      setUser(null);
    },
  };
  return <Ctx.Provider value={value}>{ready ? children : <p className="p-10 text-slate-500">Loading…</p>}</Ctx.Provider>;
}
