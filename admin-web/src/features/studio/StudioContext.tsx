import {
  createContext,
  type PropsWithChildren,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import {translate, type TranslationKey} from "./i18n";
import type {Environment, Locale, PreviewState, Role, Tone, ToastMessage} from "./types";

const SESSION_KEY = "minduel-admin-demo-session";

interface StudioContextValue {
  readonly authenticated: boolean;
  readonly mfaPending: boolean;
  readonly locale: Locale;
  readonly environment: Environment;
  readonly previewRole: Role;
  readonly previewState: PreviewState;
  readonly drawerOpen: boolean;
  readonly toasts: readonly ToastMessage[];
  readonly t: (key: TranslationKey) => string;
  readonly beginSso: () => void;
  readonly completeMfa: () => void;
  readonly signOut: () => void;
  readonly setLocale: (locale: Locale) => void;
  readonly setEnvironment: (environment: Environment) => void;
  readonly setPreviewRole: (role: Role) => void;
  readonly setPreviewState: (state: PreviewState) => void;
  readonly setDrawerOpen: (open: boolean) => void;
  readonly notify: (title: string, message: string, tone?: Tone) => void;
  readonly dismissToast: (id: number) => void;
}

const StudioContext = createContext<StudioContextValue | null>(null);

function readSession(): boolean {
  try {
    return window.sessionStorage.getItem(SESSION_KEY) === "authenticated";
  } catch {
    return false;
  }
}

export function StudioProvider({children}: PropsWithChildren) {
  const [authenticated, setAuthenticated] = useState(readSession);
  const [mfaPending, setMfaPending] = useState(false);
  const [locale, setLocale] = useState<Locale>("en");
  const [environment, setEnvironment] = useState<Environment>("STAGING");
  const [previewRole, setPreviewRole] = useState<Role>("SYSTEM_ADMINISTRATOR");
  const [previewState, setPreviewState] = useState<PreviewState>("normal");
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [toasts, setToasts] = useState<readonly ToastMessage[]>([]);
  const [toastSequence, setToastSequence] = useState(1);

  const t = useCallback((key: TranslationKey) => translate(locale, key), [locale]);

  useEffect(() => {
    document.documentElement.lang = locale;
    document.documentElement.dir = locale === "ar" ? "rtl" : "ltr";
  }, [locale]);

  const beginSso = useCallback(() => {
    setMfaPending(true);
  }, []);

  const completeMfa = useCallback(() => {
    try {
      window.sessionStorage.setItem(SESSION_KEY, "authenticated");
    } catch {
      // Session persistence is optional in restricted browser contexts.
    }
    setAuthenticated(true);
    setMfaPending(false);
  }, []);

  const signOut = useCallback(() => {
    try {
      window.sessionStorage.removeItem(SESSION_KEY);
    } catch {
      // Ignore storage failures and clear in-memory state.
    }
    setAuthenticated(false);
    setMfaPending(false);
    setDrawerOpen(false);
  }, []);

  const notify = useCallback(
    (title: string, message: string, tone: Tone = "positive") => {
      const id = toastSequence;
      setToastSequence((value) => value + 1);
      setToasts((messages) => [...messages, {id, title, message, tone}]);
    },
    [toastSequence],
  );

  const dismissToast = useCallback((id: number) => {
    setToasts((messages) => messages.filter((message) => message.id !== id));
  }, []);

  const value = useMemo<StudioContextValue>(
    () => ({
      authenticated,
      mfaPending,
      locale,
      environment,
      previewRole,
      previewState,
      drawerOpen,
      toasts,
      t,
      beginSso,
      completeMfa,
      signOut,
      setLocale,
      setEnvironment,
      setPreviewRole,
      setPreviewState,
      setDrawerOpen,
      notify,
      dismissToast,
    }),
    [
      authenticated,
      mfaPending,
      locale,
      environment,
      previewRole,
      previewState,
      drawerOpen,
      toasts,
      t,
      beginSso,
      completeMfa,
      signOut,
      notify,
      dismissToast,
    ],
  );

  return <StudioContext.Provider value={value}>{children}</StudioContext.Provider>;
}

export function useStudio(): StudioContextValue {
  const value = useContext(StudioContext);
  if (value === null) throw new Error("useStudio must be used within StudioProvider");
  return value;
}
