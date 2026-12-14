import { createContext, useContext, useState } from 'react';
import api, { tokens } from './api';

const AuthContext = createContext(null);
export const useAuth = () => useContext(AuthContext);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    try { return JSON.parse(localStorage.getItem('user')); } catch { return null; }
  });

  const finish = (data) => {
    tokens.set(data);
    setUser({ email: data.email, role: data.role });
  };

  const login = async (email, password) => finish((await api.post('/api/v1/auth/login', { email, password })).data);
  const register = async (body) => finish((await api.post('/api/v1/auth/register', body)).data);
  const logout = async () => {
    try { if (tokens.refresh) await api.post('/api/v1/auth/logout', { refreshToken: tokens.refresh }); } catch { /* ignore */ }
    tokens.clear();
    setUser(null);
  };

  return <AuthContext.Provider value={{ user, login, register, logout }}>{children}</AuthContext.Provider>;
}
