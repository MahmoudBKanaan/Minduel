import {
  createContext,
  type PropsWithChildren,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import {
  AdminApiClient,
  AdminApiError,
  type AdminAssertionRequest,
  type AdminPermission,
  type AdminSession,
} from "../../api/admin-generated";
import {translate, type TranslationKey} from "./i18n";
import type {Locale, Role, Tone, ToastMessage} from "./types";

const TOKEN_KEY = "minduel-admin-session-token";
const LOCALE_KEY = "minduel-admin-locale";

interface StudioContextValue {
  readonly authenticated: boolean;
  readonly restoringSession: boolean;
  readonly session: AdminSession | null;
  readonly roles: readonly Role[];
  readonly permissions: readonly AdminPermission[];
  readonly api: AdminApiClient;
  readonly locale: Locale;
  readonly drawerOpen: boolean;
  readonly toasts: readonly ToastMessage[];
  readonly t: (key: TranslationKey) => string;
  readonly authenticate: (assertion: AdminAssertionRequest) => Promise<void>;
  readonly stepUp: (assertion: AdminAssertionRequest) => Promise<void>;
  readonly signOut: () => Promise<void>;
  readonly hasPermission: (permission: AdminPermission) => boolean;
  readonly setLocale: (locale: Locale) => void;
  readonly setDrawerOpen: (open: boolean) => void;
  readonly notify: (title: string, message: string, tone?: Tone) => void;
  readonly dismissToast: (id: number) => void;
}

const StudioContext = createContext<StudioContextValue | null>(null);

function storedToken(): string | null {
  try {
    return window.sessionStorage.getItem(TOKEN_KEY);
  } catch {
    return null;
  }
}

function initialLocale(): Locale {
  try {
    return window.localStorage.getItem(LOCALE_KEY) === "ar" ? "ar" : "en";
  } catch {
    return "en";
  }
}

function apiBaseUrl(): string {
  const value: unknown = import.meta.env.VITE_API_BASE_URL;
  const configured = (typeof value === "string" ? value : "").replace(/\/$/, "");
  return configured === "" ? "/admin/v1" : `${configured}/admin/v1`;
}

export function StudioProvider({children}: PropsWithChildren) {
  const [token, setToken] = useState<string | null>(storedToken);
  const [session, setSession] = useState<AdminSession | null>(null);
  const [permissions, setPermissions] = useState<readonly AdminPermission[]>([]);
  const [restoringSession, setRestoringSession] = useState(token !== null);
  const [locale, setLocaleState] = useState<Locale>(initialLocale);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [toasts, setToasts] = useState<readonly ToastMessage[]>([]);
  const toastSequence = useRef(1);

  const clearSession = useCallback(() => {
    setToken(null);
    try {
      window.sessionStorage.removeItem(TOKEN_KEY);
    } catch {
      // In-memory revocation still applies in restricted browser contexts.
    }
    setSession(null);
    setPermissions([]);
    setRestoringSession(false);
    setDrawerOpen(false);
  }, []);
  const api = useMemo(
    () =>
      new AdminApiClient({
        baseUrl: apiBaseUrl(),
        getAccessToken: () => token,
        onUnauthorized: clearSession,
      }),
    [clearSession, token],
  );

  useEffect(() => {
    if (token === null) {
      return;
    }
    void api
      .currentAdministrator()
      .then((context) => {
        setSession(context.session);
        setPermissions(context.permissions);
      })
      .catch(() => {
        clearSession();
      })
      .finally(() => {
        setRestoringSession(false);
      });
  }, [api, clearSession, token]);

  const setLocale = useCallback((value: Locale) => {
    setLocaleState(value);
    try {
      window.localStorage.setItem(LOCALE_KEY, value);
    } catch {
      // Locale remains active in memory.
    }
  }, []);

  useEffect(() => {
    document.documentElement.lang = locale;
    document.documentElement.dir = locale === "ar" ? "rtl" : "ltr";
  }, [locale]);

  const authenticate = useCallback(
    async (assertion: AdminAssertionRequest) => {
      const issued = await api.authenticate(assertion);
      setToken(issued.token);
      try {
        window.sessionStorage.setItem(TOKEN_KEY, issued.token);
      } catch {
        // The authoritative token remains memory-resident for this page lifetime.
      }
      setSession(issued.session);
      setPermissions(issued.permissions);
    },
    [api],
  );

  const stepUp = useCallback(
    async (assertion: AdminAssertionRequest) => {
      const context = await api.stepUp(assertion);
      setSession(context.session);
      setPermissions(context.permissions);
    },
    [api],
  );

  const signOut = useCallback(async () => {
    try {
      if (token !== null) await api.logout();
    } catch (error) {
      if (!(error instanceof AdminApiError) || error.problem.status !== 401) throw error;
    } finally {
      clearSession();
    }
  }, [api, clearSession, token]);

  const notify = useCallback((title: string, message: string, tone: Tone = "positive") => {
    const id = toastSequence.current++;
    setToasts((messages) => [...messages, {id, title, message, tone}]);
  }, []);

  const dismissToast = useCallback((id: number) => {
    setToasts((messages) => messages.filter((message) => message.id !== id));
  }, []);

  const hasPermission = useCallback(
    (permission: AdminPermission) => permissions.includes(permission),
    [permissions],
  );
  const t = useCallback((key: TranslationKey) => translate(locale, key), [locale]);
  const roles: readonly Role[] = session?.roles ?? [];

  const value: StudioContextValue = {
    authenticated: session !== null,
    restoringSession,
    session,
    roles,
    permissions,
    api,
    locale,
    drawerOpen,
    toasts,
    t,
    authenticate,
    stepUp,
    signOut,
    hasPermission,
    setLocale,
    setDrawerOpen,
    notify,
    dismissToast,
  };

  return <StudioContext.Provider value={value}>{children}</StudioContext.Provider>;
}

export function useStudio(): StudioContextValue {
  const value = useContext(StudioContext);
  if (value === null) throw new Error("useStudio must be used within StudioProvider");
  return value;
}
