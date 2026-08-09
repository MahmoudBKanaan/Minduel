import {useEffect} from "react";
import {NavLink, Navigate, Outlet, useLocation, useNavigate} from "react-router";
import {Icon} from "../../components/Icon";
import {Badge, Button, IconButton} from "../../components/Primitives";
import {navigation, roleLabels} from "./navigation";
import {useStudio} from "./StudioContext";

export function ProtectedShell() {
  const location = useLocation();
  const navigate = useNavigate();
  const {
    authenticated,
    restoringSession,
    session,
    roles,
    permissions,
    drawerOpen,
    locale,
    setDrawerOpen,
    setLocale,
    signOut,
    t,
    toasts,
    dismissToast,
  } = useStudio();

  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname, setDrawerOpen]);
  if (restoringSession)
    return (
      <main aria-busy="true" className="auth-page">
        <p>Restoring administrator session…</p>
      </main>
    );
  if (!authenticated || session === null)
    return <Navigate replace state={{from: location.pathname}} to="/login" />;

  const availableGroups = navigation
    .map((group) => ({
      ...group,
      items: group.items.filter((item) =>
        item.permissions.some((permission) => permissions.includes(permission)),
      ),
    }))
    .filter((group) => group.items.length > 0);
  const initials = session.displayName
    .split(/\s+/)
    .map((part) => part[0])
    .join("")
    .slice(0, 2)
    .toUpperCase();

  const handleSignOut = async () => {
    await signOut();
    navigate("/login", {replace: true});
  };

  return (
    <div className="studio-app">
      <div
        className={`drawer-scrim${drawerOpen ? " drawer-scrim--visible" : ""}`}
        onClick={() => {
          setDrawerOpen(false);
        }}
        role="presentation"
      />
      <aside className={`studio-drawer${drawerOpen ? " studio-drawer--open" : ""}`}>
        <div className="drawer-brand">
          <span className="brand-mark">M</span>
          <div>
            <strong>Minduel</strong>
            <span>Control Studio</span>
          </div>
          <IconButton
            className="drawer-close"
            icon="close"
            label="Close navigation"
            onClick={() => {
              setDrawerOpen(false);
            }}
          />
        </div>
        <div className="environment-card">
          <span className="environment-dot environment-dot--staging" />
          <div>
            <strong>LOCAL</strong>
            <span>Authoritative local data</span>
          </div>
          <Icon name="check" />
        </div>
        <nav aria-label="Primary administration navigation" className="drawer-nav">
          {availableGroups.map((group) => (
            <section className="nav-group" key={group.labelKey}>
              <h2>{t(group.labelKey as Parameters<typeof t>[0])}</h2>
              {group.items.map((item) => (
                <NavLink
                  className={({isActive}) => `nav-item${isActive ? " nav-item--active" : ""}`}
                  key={item.path}
                  to={item.path}
                >
                  <Icon name={item.icon} />
                  <span>{t(item.labelKey as Parameters<typeof t>[0])}</span>
                </NavLink>
              ))}
            </section>
          ))}
        </nav>
        <div className="drawer-footer">
          <div className="operator-card">
            <span className="avatar">{initials}</span>
            <div>
              <strong>{session.displayName}</strong>
              <span>{roles.map((role) => roleLabels[role]).join(", ")}</span>
            </div>
          </div>
          <Button icon="logout" onClick={() => void handleSignOut()} variant="text">
            Sign out
          </Button>
        </div>
      </aside>
      <div className="studio-main">
        <header className="topbar">
          <div className="topbar__start">
            <IconButton
              className="topbar-menu"
              icon="menu"
              label="Open navigation"
              onClick={() => {
                setDrawerOpen(true);
              }}
            />
            <div className="topbar-context">
              <span>{t("app.name")}</span>
              <Badge tone="positive">LOCAL · AUTHENTICATED</Badge>
            </div>
          </div>
          <div className="topbar__controls">
            {session.stepUpSatisfied ? (
              <Badge tone="positive">Step-up active</Badge>
            ) : (
              <Button onClick={() => navigate("/mfa")} variant="outlined">
                Establish step-up
              </Button>
            )}
            <button
              className="topbar-language"
              onClick={() => {
                setLocale(locale === "en" ? "ar" : "en");
              }}
              type="button"
            >
              <Icon name="language" />
              <span>{locale === "en" ? "العربية" : "English"}</span>
            </button>
            <div className="topbar-avatar" title={session.displayName}>
              {initials}
            </div>
          </div>
        </header>
        <main className="page-canvas">
          <Outlet />
        </main>
      </div>
      <div aria-live="polite" className="toast-region">
        {toasts.map((toast) => (
          <section className={`toast toast--${toast.tone}`} key={toast.id} role="status">
            <Icon name={toast.tone === "critical" ? "warning" : "check"} />
            <div>
              <strong>{toast.title}</strong>
              <p>{toast.message}</p>
            </div>
            <IconButton
              icon="close"
              label="Dismiss notification"
              onClick={() => {
                dismissToast(toast.id);
              }}
            />
          </section>
        ))}
      </div>
    </div>
  );
}
