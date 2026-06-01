import { createContext, useContext, useEffect, useState, ReactNode } from "react";
import { apiClient, registerUnauthorizedHandler, setSessionId } from "../api/client";

export type UserRole = "CLIENT" | "OPERATOR";

export type AuthUser = {
  userId: string;
  role: UserRole;
  email?: string;
};

type AuthContextValue = {
  user: AuthUser | null;
  loading: boolean;
  completeAuth: (params: { userId: string; role: UserRole; email?: string }) => void;
  logout: () => void;
};

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      setUser(null);
    });
    return () => registerUnauthorizedHandler(null);
  }, []);

  useEffect(() => {
    apiClient.get("/auth/me")
      .then(res => {
        const d = res.data;
        setUser({ userId: d.user_id, role: d.role, email: d.email });
      })
      .catch(() => setUser(null))
      .finally(() => setLoading(false));
  }, []);

  const completeAuth = ({ userId, role, email }: { userId: string; role: UserRole; email?: string }) => {
    setUser({ userId, role, email });
  };

  const logout = () => {
    apiClient.post("/auth/logout").catch(() => {});
    setSessionId(null);
    setUser(null);
  };

  return (
    <AuthContext.Provider value={{ user, loading, completeAuth, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used within an AuthProvider");
  return ctx;
}
