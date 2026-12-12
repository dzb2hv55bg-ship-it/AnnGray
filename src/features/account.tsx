import { createContext, useCallback, useContext, useEffect, useRef, useState, type PropsWithChildren } from 'react';
import { api, apiAvailable, type Tokens, type User } from './api';
import { eraseSession, readSession, saveSession } from './session-storage';

type Session = Tokens & {user: User;expiresAt:number};
type Account = {
  session: Session | null;
  ready: boolean;
  authenticate: (tokens: Tokens) => Promise<void>;
  accessToken: () => Promise<string>;
  logout: () => Promise<void>;
};
const Context = createContext<Account | null>(null);

export function AccountProvider({ children }: PropsWithChildren) {
  const current = useRef<Session | null>(null);
  const refreshing = useRef<Promise<string> | null>(null);
  const [session, setSession] = useState<Session | null>(null);
  const [ready, setReady] = useState(false);
  useEffect(() => {
    let active = true;
    if (!apiAvailable) { setReady(true); return; }
    readSession().then(raw => {
      if (!active || !raw) return;
      const saved = JSON.parse(raw) as Session & {origin?:string};
      if (saved.origin !== process.env.EXPO_PUBLIC_MOMENTO_API_URL) return;
      current.current = saved;
      setSession(saved);
    }).catch(() => undefined).finally(() => { if (active) setReady(true); });
    return () => { active = false; };
  }, []);
  const persist = useCallback(async (value: Session) => {
    await saveSession(JSON.stringify({...value, origin:process.env.EXPO_PUBLIC_MOMENTO_API_URL}));
    current.current = value;
    setSession(value);
  }, []);
  const authenticate = useCallback(async (tokens: Tokens) => {
    const {user} = await api<{user:User}>('/v1/auth/me','GET',undefined,tokens.accessToken);
    await persist({...tokens,user,expiresAt:Date.now()+tokens.expiresIn*1000});
  }, [persist]);
  const accessToken = useCallback(async () => {
    const active = current.current;
    if (!active) throw new Error('Сначала войди в аккаунт.');
    if (active.expiresAt > Date.now()+60_000) return active.accessToken;
    if (!refreshing.current) {
      refreshing.current = api<Tokens>('/v1/auth/refresh','POST',{refreshToken:active.refreshToken})
        .then(async tokens => {
          if (current.current !== active) throw new Error('Аккаунт изменился.');
          await persist({...active,...tokens,expiresAt:Date.now()+tokens.expiresIn*1000});
          return tokens.accessToken;
        }).finally(() => { refreshing.current = null; });
    }
    return refreshing.current;
  }, [persist]);
  const logout = useCallback(async () => {
    await refreshing.current?.catch(() => undefined);
    const previous = current.current;
    current.current = null;
    setSession(null);
    await eraseSession();
    if (previous) await api('/v1/auth/logout','POST',{refreshToken:previous.refreshToken});
  }, []);
  return <Context.Provider value={{session,ready,authenticate,accessToken,logout}}>{children}</Context.Provider>;
}

export function useAccount() {
  const value = useContext(Context);
  if (!value) throw new Error('Missing account provider');
  return value;
}
