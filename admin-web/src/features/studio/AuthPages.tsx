import {useEffect, useState} from "react";
import {Navigate, useNavigate} from "react-router";
import {Button, Badge, Banner, IconButton} from "../../components/Primitives";
import {Icon} from "../../components/Icon";
import {useStudio} from "./StudioContext";

export function LoginPage() {
  const navigate = useNavigate();
  const {authenticated, beginSso, locale, setLocale, t} = useStudio();
  const [redirecting, setRedirecting] = useState(false);

  if (authenticated) return <Navigate replace to="/overview" />;

  const handleSso = () => {
    setRedirecting(true);
    beginSso();
    window.setTimeout(() => navigate("/mfa"), 450);
  };

  return (
    <main className="auth-page">
      <h1 className="sr-only">Minduel Administration</h1>
      <p className="sr-only">Authorised staff access only.</p>
      <div aria-hidden="true" className="auth-motif auth-motif--one" />
      <div aria-hidden="true" className="auth-motif auth-motif--two" />
      <header className="auth-page__topbar">
        <div className="auth-wordmark-mini">
          <span className="brand-mark brand-mark--small">M</span>
          <span>Minduel</span>
        </div>
        <div className="auth-language">
          <Icon name="language" />
          <button
            onClick={() => {
              setLocale(locale === "en" ? "ar" : "en");
            }}
            type="button"
          >
            {locale === "en" ? "العربية" : "English"}
          </button>
        </div>
      </header>

      <section aria-labelledby="login-title" className="auth-card">
        <div className="auth-card__brand">
          <span className="brand-mark">M</span>
          <div>
            <strong>{t("app.name")}</strong>
            <span>Privileged administration</span>
          </div>
        </div>
        <Badge tone="warning">Prototype · no real SSO</Badge>
        <div className="auth-card__heading">
          <h2 id="login-title">{t("auth.secure")}</h2>
          <p>{t("auth.notice")}</p>
        </div>
        <Button disabled={redirecting} icon={redirecting ? "refresh" : "arrow"} onClick={handleSso}>
          {redirecting ? "Redirecting securely…" : t("auth.sso")}
        </Button>
        <Button icon="key" variant="outlined">
          Use approved backup identity
        </Button>

        <div className="security-points">
          <div>
            <Icon name="check" />
            <span>Phishing-resistant MFA required</span>
          </div>
          <div>
            <Icon name="check" />
            <span>Short, inactivity-limited sessions</span>
          </div>
          <div>
            <Icon name="check" />
            <span>All privileged access is audited</span>
          </div>
          <div>
            <Icon name="check" />
            <span>Separate administrator identity boundary</span>
          </div>
        </div>
        <Banner title="Security notice" tone="neutral">
          Minduel staff will never ask for a participant password, token or secret through this
          portal.
        </Banner>
        <div className="auth-card__links">
          <button type="button">Access help</button>
          <span aria-hidden="true">•</span>
          <button type="button">Security contact</button>
        </div>
      </section>
      <footer className="auth-footer">
        <span>Restricted system · Access is monitored</span>
        <span>Correlation ID: AUTH-2026-07-22-1047</span>
      </footer>
    </main>
  );
}

export function MfaPage() {
  const navigate = useNavigate();
  const {authenticated, completeMfa, mfaPending, signOut, t} = useStudio();
  const [seconds, setSeconds] = useState(113);
  const [waiting, setWaiting] = useState(false);

  useEffect(() => {
    const timer = window.setInterval(() => {
      setSeconds((value) => Math.max(0, value - 1));
    }, 1000);
    return () => {
      window.clearInterval(timer);
    };
  }, []);

  if (authenticated) return <Navigate replace to="/overview" />;
  if (!mfaPending) return <Navigate replace to="/login" />;

  const verify = () => {
    setWaiting(true);
    window.setTimeout(() => {
      completeMfa();
      navigate("/overview", {replace: true});
    }, 700);
  };

  return (
    <main className="auth-page auth-page--mfa">
      <header className="auth-page__topbar">
        <div className="auth-wordmark-mini">
          <span className="brand-mark brand-mark--small">M</span>
          <span>Minduel</span>
        </div>
        <IconButton icon="logout" label="Sign out" onClick={signOut} />
      </header>
      <section aria-labelledby="mfa-title" className="auth-card auth-card--mfa">
        <div className="mfa-icon">
          <Icon name="key" />
        </div>
        <Badge tone="warning">Simulated MFA challenge</Badge>
        <div className="auth-card__heading">
          <h1 id="mfa-title">{t("auth.mfa")}</h1>
          <p>A security key or platform passkey is required to finish signing in.</p>
        </div>
        <div className="identity-summary">
          <span className="avatar avatar--small">AA</span>
          <div>
            <strong>a••••@minduel.internal</strong>
            <span>Organisation identity</span>
          </div>
          <Badge tone="positive">Verified SSO</Badge>
        </div>
        <Button disabled={waiting || seconds === 0} icon="key" onClick={verify}>
          {waiting ? "Waiting for authenticator…" : t("auth.passkey")}
        </Button>
        <Button variant="text">Try another approved method</Button>
        <div aria-live="polite" className="challenge-timer">
          <span>Challenge expires in</span>
          <strong>
            {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, "0")}
          </strong>
        </div>
        <Banner title="Safe verification" tone="neutral">
          This challenge never requests a participant password, session token or recovery secret.
        </Banner>
        <button className="text-link" onClick={signOut} type="button">
          Sign out safely
        </button>
      </section>
    </main>
  );
}
