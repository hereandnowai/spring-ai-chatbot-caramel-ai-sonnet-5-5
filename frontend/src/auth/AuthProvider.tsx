import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { register as createAccount } from './authClient';
import type { Me } from './authClient';

export type AuthStatus = 'loading' | 'signedOut' | 'signedIn';

export interface Auth {
  status: AuthStatus;
  /** The signed-in user, or null when nobody is signed in. */
  user: Me | null;
  /** Creates an account and signs in as it. Rejects with an `AuthError` when it is refused. */
  register: (email: string, password: string) => Promise<void>;
}

const AuthContext = createContext<Auth | null>(null);

/**
 * Holds who is signed in, for the whole app. Only the user's id and address are kept, in memory:
 * the session itself is a cookie that scripts cannot read.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<{ status: AuthStatus; user: Me | null }>({
    status: 'signedOut',
    user: null,
  });

  const register = useCallback(async (email: string, password: string) => {
    const user = await createAccount(email, password);
    setSession({ status: 'signedIn', user });
  }, []);

  const auth = useMemo(() => ({ ...session, register }), [session, register]);

  return <AuthContext.Provider value={auth}>{children}</AuthContext.Provider>;
}

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (auth === null) {
    throw new Error('useAuth must be used inside an AuthProvider');
  }
  return auth;
}
