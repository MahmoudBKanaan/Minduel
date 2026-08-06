import {useEffect} from "react";
import {NavLink, Navigate, Outlet, useLocation, useNavigate} from "react-router";
import {Icon} from "../../components/Icon";
import {Badge, Banner, Button, IconButton, Select} from "../../components/Primitives";
import {navigation, allRoles, roleLabels} from "./navigation";
import {useStudio} from "./StudioContext";
import type {PreviewState, Role} from "./types";

export function ProtectedShell() {
  const location = useLocation();
  const navigate = useNavigate();
  const {
    authenticated,
    drawerOpen,
    environment,
    locale,
    previewRole,
    previewState,
    setDrawerOpen,
    setEnvironment,
    setLocale,
    setPreviewRole,
    setPreviewState,
    signOut,
    t,
    toasts,
    dismissToast,
  } = useStudio();

  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname, setDrawerOpen]);

  if (!authenticated) return <Navigate replace state={{from: location.pathname}} to="/login" />;

  const availableGroups = navigation
    .map((group) => ({
      ...group,
      items: group.items.filter((item) => item.roles.includes(previewRole)),
    }))
    .filter((group) => group.items.length > 0);

  const handleSignOut = () => {
    signOut();
    navigate("/login", {replace: true});
  };

  return (
    <div className="studio-app">
      <h1 className="sr-only">Minduel Administration</h1>
      <p className="sr-only">Authorised staff access only.</p>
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
          <span className={`environment-dot environment-dot--${environment.toLowerCase()}`} />
          <div>
            <strong>
              {environment === "STAGING"
                ? `${t("common.staging")} preview`
                : `${t("common.production")} preview`}
            </strong>
            <span>Region: me-central2 (Dammam)</span>
          </div>
          <Icon name="chevron" />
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
            <span className="avatar">AA</span>
            <div>
              <strong>Amina Al-Harbi</strong>
              <span>{roleLabels[previewRole]}</span>
            </div>
            <IconButton icon="more" label="Account options" />
          </div>
          <Button icon="logout" onClick={handleSignOut} variant="text">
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
              <Badge tone="warning">{environment} PREVIEW</Badge>
            </div>
          </div>
          <div className="topbar__controls">
            <label className="topbar-select">
              <span>Preview role</span>
              <Select
                value={previewRole}
                onChange={(event) => {
                  setPreviewRole(event.target.value as Role);
                }}
              >
                {allRoles.map((role) => (
                  <option key={role} value={role}>
                    {roleLabels[role]}
                  </option>
                ))}
              </Select>
            </label>
            <label className="topbar-select topbar-select--state">
              <span>State</span>
              <Select
                value={previewState}
                onChange={(event) => {
                  setPreviewState(event.target.value as PreviewState);
                }}
              >
                <option value="normal">{t("common.normal")}</option>
                <option value="loading">{t("common.loading")}</option>
                <option value="empty">{t("common.empty")}</option>
                <option value="error">{t("common.error")}</option>
                <option value="forbidden">{t("common.forbidden")}</option>
                <option value="stale">{t("common.stale")}</option>
              </Select>
            </label>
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
            <button
              className="topbar-environment"
              onClick={() => {
                setEnvironment(environment === "STAGING" ? "PRODUCTION" : "STAGING");
              }}
              type="button"
            >
              <span className={`environment-dot environment-dot--${environment.toLowerCase()}`} />
              <span>{environment}</span>
            </button>
            <IconButton icon="support" label="Help" />
            <div className="topbar-avatar">AA</div>
          </div>
        </header>
        <main className="page-canvas">
          <Banner title="Prototype only" tone="warning">
            This interface uses synthetic fixtures and simulated actions. No privileged request is
            sent to an authoritative administrator service.
          </Banner>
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
