import {useState} from "react";
import {Navigate, useNavigate} from "react-router";
import {AdminApiError} from "../../api/admin-generated";
import {Badge, Banner, Button, Field, TextInput} from "../../components/Primitives";
import {useStudio} from "./StudioContext";

const LOCAL_ISSUER = "https://auth.minduel.local/admin";

function message(error: unknown): string {
  return error instanceof AdminApiError
    ? `${error.problem.title} (${error.problem.code}; ${error.problem.correlationId})`
    : "The administrator service is unavailable.";
}

export function LoginPage() {
  const navigate = useNavigate();
  const {authenticated, authenticate, locale, restoringSession, setLocale, t} = useStudio();
  const [issuer, setIssuer] = useState(LOCAL_ISSUER);
  const [subject, setSubject] = useState("");
  const [assertion, setAssertion] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (authenticated) return <Navigate replace to="/overview" />;

  const submit = async () => {
    setPending(true);
    setError(null);
    try {
      await authenticate({issuer, subject, assertion});
      navigate("/overview", {replace: true});
    } catch (failure) {
      setError(message(failure));
    } finally {
      setPending(false);
    }
  };

  return (
    <main className="auth-page">
      <header className="auth-page__topbar">
        <div className="auth-wordmark-mini">
          <span className="brand-mark brand-mark--small">M</span>
          <span>Minduel</span>
        </div>
        <button
          className="auth-language-toggle"
          onClick={() => {
            setLocale(locale === "en" ? "ar" : "en");
          }}
          type="button"
        >
          {locale === "en" ? "العربية" : "English"}
        </button>
      </header>
      <section aria-labelledby="login-title" className="auth-card">
        <div className="auth-card__brand">
          <span className="brand-mark">M</span>
          <strong>{t("app.name")}</strong>
        </div>
        <Badge tone="positive">Authoritative local administrator service</Badge>
        <div className="auth-card__heading">
          <h1 id="login-title">{t("auth.secure")}</h1>
          <p>Use an assertion issued by the approved local administrator identity provider.</p>
        </div>
        {error === null ? null : (
          <Banner title="Authentication failed" tone="critical">
            {error}
          </Banner>
        )}
        <Field label="Issuer">
          <TextInput
            onChange={(event) => {
              setIssuer(event.target.value);
            }}
            required
            value={issuer}
          />
        </Field>
        <Field label="Administrator subject">
          <TextInput
            autoComplete="username"
            onChange={(event) => {
              setSubject(event.target.value);
            }}
            required
            value={subject}
          />
        </Field>
        <Field hint="Assertions are never persisted by the SPA." label="Signed assertion">
          <TextInput
            autoComplete="current-password"
            minLength={32}
            onChange={(event) => {
              setAssertion(event.target.value);
            }}
            required
            type="password"
            value={assertion}
          />
        </Field>
        <Button
          disabled={pending || restoringSession || subject === "" || assertion.length < 32}
          icon="key"
          onClick={() => void submit()}
        >
          {pending || restoringSession ? "Verifying…" : "Authenticate"}
        </Button>
        <Banner title="Security notice" tone="neutral">
          The returned opaque session is validated by the server on every request and expires after
          inactivity.
        </Banner>
      </section>
    </main>
  );
}

export function MfaPage() {
  const navigate = useNavigate();
  const {authenticated, session, stepUp} = useStudio();
  const [issuer, setIssuer] = useState(LOCAL_ISSUER);
  const [subject, setSubject] = useState("");
  const [assertion, setAssertion] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!authenticated) return <Navigate replace to="/login" />;
  if (session?.stepUpSatisfied === true) return <Navigate replace to="/overview" />;

  const submit = async () => {
    setPending(true);
    setError(null);
    try {
      await stepUp({issuer, subject, assertion});
      navigate("/overview", {replace: true});
    } catch (failure) {
      setError(message(failure));
    } finally {
      setPending(false);
    }
  };

  return (
    <main className="auth-page auth-page--mfa">
      <section aria-labelledby="mfa-title" className="auth-card auth-card--mfa">
        <Badge tone="warning">Server-verified step-up</Badge>
        <div className="auth-card__heading">
          <h1 id="mfa-title">Step-up authentication</h1>
          <p>Re-authenticate the current administrator before a high-risk operation.</p>
        </div>
        {error === null ? null : (
          <Banner title="Step-up failed" tone="critical">
            {error}
          </Banner>
        )}
        <Field label="Issuer">
          <TextInput
            onChange={(event) => {
              setIssuer(event.target.value);
            }}
            value={issuer}
          />
        </Field>
        <Field label="Administrator subject">
          <TextInput
            onChange={(event) => {
              setSubject(event.target.value);
            }}
            value={subject}
          />
        </Field>
        <Field label="Signed assertion">
          <TextInput
            minLength={32}
            onChange={(event) => {
              setAssertion(event.target.value);
            }}
            type="password"
            value={assertion}
          />
        </Field>
        <Button
          disabled={pending || assertion.length < 32}
          icon="key"
          onClick={() => void submit()}
        >
          {pending ? "Verifying…" : "Establish step-up session"}
        </Button>
      </section>
    </main>
  );
}
