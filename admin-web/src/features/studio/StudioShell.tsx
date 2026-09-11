import {useEffect, useRef, useState} from "react";
import {NavLink, Navigate, Outlet, useLocation, useNavigate} from "react-router";
import {Icon} from "../../components/Icon";
import {Badge, Button, IconButton} from "../../components/Primitives";
import {BackendStatusButton} from "./BackendStatusButton";
import {navigation} from "./navigation";
import {useStudio} from "./StudioContext";

export function ProtectedShell() {
  const location = useLocation();
  const navigate = useNavigate();
  const {
    authenticated,
    restoringSession,
    session,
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
  const [profileMenuOpen, setProfileMenuOpen] = useState(false);
  const profileMenuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname, setDrawerOpen]);

  useEffect(() => {
    if (!profileMenuOpen) return;

    const closeOnOutsidePress = (event: PointerEvent) => {
      if (event.target instanceof Node && !profileMenuRef.current?.contains(event.target)) {
        setProfileMenuOpen(false);
      }
    };
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setProfileMenuOpen(false);
    };

    document.addEventListener("pointerdown", closeOnOutsidePress);
    document.addEventListener("keydown", closeOnEscape);
    return () => {
      document.removeEventListener("pointerdown", closeOnOutsidePress);
      document.removeEventListener("keydown", closeOnEscape);
    };
  }, [profileMenuOpen]);

  const availableGroups = navigation
    .map((group) => ({
      ...group,
      items: group.items.filter((item) =>
        item.permissions.some((permission) => permissions.includes(permission)),
      ),
    }))
    .filter((group) => group.items.length > 0);
  const activeGroupKey =
    availableGroups.find((group) =>
      group.items.some(
        (item) => location.pathname === item.path || location.pathname.startsWith(`${item.path}/`),
      ),
    )?.labelKey ?? null;
  const [expandedGroup, setExpandedGroup] = useState<{route: string | null; key: string | null}>({
    route: activeGroupKey,
    key: activeGroupKey,
  });
  const expandedGroupKey =
    expandedGroup.route === activeGroupKey ? expandedGroup.key : activeGroupKey;

  if (restoringSession)
    return (
      <main aria-busy="true" className="auth-page">
        <p>Restoring administrator session…</p>
      </main>
    );
  if (!authenticated || session === null)
    return <Navigate replace state={{from: location.pathname}} to="/login" />;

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
        <nav aria-label="Primary administration navigation" className="drawer-nav">
          {availableGroups.map((group) => {
            const expanded = expandedGroupKey === group.labelKey;
            const itemContainerId = `nav-group-${group.labelKey.replaceAll(".", "-")}`;
            return (
              <section className="nav-group" key={group.labelKey}>
                <h2>
                  <button
                    aria-controls={itemContainerId}
                    aria-expanded={expanded}
                    className="nav-group__toggle"
                    onClick={() => {
                      setExpandedGroup({
                        route: activeGroupKey,
                        key: expanded ? null : group.labelKey,
                      });
                    }}
                    type="button"
                  >
                    <span>{t(group.labelKey as Parameters<typeof t>[0])}</span>
                    <Icon
                      className={`icon nav-group__chevron${expanded ? " nav-group__chevron--expanded" : ""}`}
                      name="chevron"
                    />
                  </button>
                </h2>
                <div hidden={!expanded} id={itemContainerId}>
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
                </div>
              </section>
            );
          })}
        </nav>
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
            <BackendStatusButton />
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
            <div className="topbar-profile" ref={profileMenuRef}>
              <button
                aria-controls="topbar-profile-menu"
                aria-expanded={profileMenuOpen}
                aria-haspopup="menu"
                aria-label={`Open profile menu for ${session.displayName}`}
                className="topbar-avatar topbar-avatar--button"
                onClick={() => {
                  setProfileMenuOpen((open) => !open);
                }}
                title={session.displayName}
                type="button"
              >
                {initials}
              </button>
              {profileMenuOpen ? (
                <div
                  aria-label="Profile"
                  className="topbar-profile-card"
                  id="topbar-profile-menu"
                  role="menu"
                >
                  <div className="topbar-profile-card__identity">
                    <strong>{session.displayName}</strong>
                    <span>Administrator</span>
                  </div>
                  <Button
                    className="topbar-profile-card__sign-out"
                    icon="logout"
                    onClick={() => void handleSignOut()}
                    role="menuitem"
                    variant="text"
                  >
                    Sign out
                  </Button>
                </div>
              ) : null}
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
