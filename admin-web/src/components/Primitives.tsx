import {
  type ButtonHTMLAttributes,
  type ComponentProps,
  type InputHTMLAttributes,
  type PropsWithChildren,
  type ReactNode,
  useEffect,
  useId,
  useRef,
  useState,
} from "react";
import {Icon} from "./Icon";
import type {Tone} from "../features/studio/types";

export function Button({
  variant = "filled",
  icon,
  children,
  className,
  ...props
}: PropsWithChildren<
  ButtonHTMLAttributes<HTMLButtonElement> & {
    readonly variant?: "filled" | "tonal" | "outlined" | "text" | "danger";
    readonly icon?: string;
  }
>) {
  const classes = ["button", `button--${variant}`, className].filter(Boolean).join(" ");
  return (
    <button className={classes} type="button" {...props}>
      {icon === undefined ? null : <Icon name={icon} />}
      <span>{children}</span>
    </button>
  );
}

export function IconButton({
  label,
  icon,
  className,
  ...props
}: ComponentProps<"button"> & {
  readonly label: string;
  readonly icon: string;
}) {
  const classes = ["icon-button", className].filter(Boolean).join(" ");
  return (
    <button aria-label={label} className={classes} title={label} type="button" {...props}>
      <Icon name={icon} />
    </button>
  );
}

export function Badge({children, tone = "neutral"}: PropsWithChildren<{readonly tone?: Tone}>) {
  return <span className={`badge badge--${tone}`}>{children}</span>;
}

export function StatusBadge({
  children,
  tone = "neutral",
}: PropsWithChildren<{readonly tone?: Tone}>) {
  return (
    <span className={`status-badge status-badge--${tone}`}>
      <span aria-hidden="true" className="status-badge__dot" />
      {children}
    </span>
  );
}

export function Card({
  children,
  className,
  elevated = false,
}: PropsWithChildren<{readonly className?: string; readonly elevated?: boolean}>) {
  const classes = ["card", elevated ? "card--elevated" : "", className].filter(Boolean).join(" ");
  return <section className={classes}>{children}</section>;
}

export function CardHeader({
  title,
  subtitle,
  action,
}: {
  readonly title: ReactNode;
  readonly subtitle?: ReactNode;
  readonly action?: ReactNode;
}) {
  return (
    <header className="card-header">
      <div>
        <h2 className="card-title">{title}</h2>
        {subtitle === undefined ? null : <p className="card-subtitle">{subtitle}</p>}
      </div>
      {action === undefined ? null : <div className="card-header__action">{action}</div>}
    </header>
  );
}

export function PageHeader({
  title,
  eyebrow,
  description,
  meta,
  actions,
}: {
  readonly title: ReactNode;
  readonly eyebrow?: ReactNode;
  readonly description?: ReactNode;
  readonly meta?: ReactNode;
  readonly actions?: ReactNode;
}) {
  return (
    <header className="page-header">
      <div className="page-header__main">
        {eyebrow === undefined ? null : <div className="eyebrow">{eyebrow}</div>}
        <div className="page-header__title-row">
          <h1>{title}</h1>
          {meta === undefined ? null : <div className="page-header__meta">{meta}</div>}
        </div>
        {description === undefined ? null : (
          <p className="page-header__description">{description}</p>
        )}
      </div>
      {actions === undefined ? null : <div className="page-header__actions">{actions}</div>}
    </header>
  );
}

export function SearchField({
  label = "Search",
  className,
  ...props
}: InputHTMLAttributes<HTMLInputElement> & {readonly label?: string}) {
  return (
    <label className={["search-field", className].filter(Boolean).join(" ")}>
      <span className="sr-only">{label}</span>
      <Icon name="search" />
      <input aria-label={label} type="search" {...props} />
    </label>
  );
}

export function Field({
  label,
  hint,
  error,
  children,
}: PropsWithChildren<{
  readonly label: string;
  readonly hint?: string;
  readonly error?: string;
}>) {
  const hintId = useId();
  return (
    <label className="field">
      <span className="field__label">{label}</span>
      <span aria-describedby={hint === undefined ? undefined : hintId}>{children}</span>
      {hint === undefined ? null : (
        <span className="field__hint" id={hintId}>
          {hint}
        </span>
      )}
      {error === undefined ? null : <span className="field__error">{error}</span>}
    </label>
  );
}

export function TextInput(props: InputHTMLAttributes<HTMLInputElement>) {
  return <input className="text-input" {...props} />;
}

export function Select({
  children,
  ...props
}: PropsWithChildren<React.SelectHTMLAttributes<HTMLSelectElement>>) {
  return (
    <select className="select-input" {...props}>
      {children}
    </select>
  );
}

export function TextArea(props: React.TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return <textarea className="text-area" {...props} />;
}

export function Chip({
  children,
  selected = false,
  onClick,
}: PropsWithChildren<{readonly selected?: boolean; readonly onClick?: () => void}>) {
  if (onClick === undefined) {
    return <span className={`chip${selected ? " chip--selected" : ""}`}>{children}</span>;
  }
  return (
    <button
      aria-pressed={selected}
      className={`chip chip--button${selected ? " chip--selected" : ""}`}
      onClick={onClick}
      type="button"
    >
      {children}
    </button>
  );
}

export function Switch({
  checked,
  label,
  disabled = false,
  onChange,
}: {
  readonly checked: boolean;
  readonly label: string;
  readonly disabled?: boolean;
  readonly onChange: (checked: boolean) => void;
}) {
  return (
    <label className={`switch-row${disabled ? " switch-row--disabled" : ""}`}>
      <span>{label}</span>
      <input
        checked={checked}
        disabled={disabled}
        onChange={(event) => {
          onChange(event.target.checked);
        }}
        type="checkbox"
      />
      <span aria-hidden="true" className="switch-track">
        <span className="switch-thumb" />
      </span>
    </label>
  );
}

export interface Column<T> {
  readonly key: string;
  readonly header: ReactNode;
  readonly cell: (row: T) => ReactNode;
  readonly align?: "start" | "center" | "end";
  readonly className?: string;
}

export function DataTable<T>({
  columns,
  rows,
  rowKey,
  onRowClick,
  caption,
}: {
  readonly columns: readonly Column<T>[];
  readonly rows: readonly T[];
  readonly rowKey: (row: T) => string;
  readonly onRowClick?: (row: T) => void;
  readonly caption?: string;
}) {
  return (
    <div className="table-scroll">
      <table className="data-table">
        {caption === undefined ? null : <caption className="sr-only">{caption}</caption>}
        <thead>
          <tr>
            {columns.map((column) => (
              <th className={column.className} key={column.key} scope="col">
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr
              className={onRowClick === undefined ? undefined : "data-table__clickable"}
              key={rowKey(row)}
              onKeyDown={
                onRowClick === undefined
                  ? undefined
                  : (event) => {
                      if (event.key === "Enter" || event.key === " ") {
                        event.preventDefault();
                        onRowClick(row);
                      }
                    }
              }
              onClick={
                onRowClick === undefined
                  ? undefined
                  : () => {
                      onRowClick(row);
                    }
              }
              tabIndex={onRowClick === undefined ? undefined : 0}
            >
              {columns.map((column) => (
                <td
                  className={[column.className, column.align ? `align-${column.align}` : ""]
                    .filter(Boolean)
                    .join(" ")}
                  key={column.key}
                >
                  {column.cell(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function StatCard({
  label,
  value,
  detail,
  tone = "neutral",
  icon,
}: {
  readonly label: string;
  readonly value: ReactNode;
  readonly detail?: ReactNode;
  readonly tone?: Tone;
  readonly icon?: string;
}) {
  return (
    <Card className={`stat-card stat-card--${tone}`}>
      <div className="stat-card__top">
        <span className="stat-card__label">{label}</span>
        {icon === undefined ? null : (
          <span className="stat-card__icon">
            <Icon name={icon} />
          </span>
        )}
      </div>
      <div className="stat-card__value">{value}</div>
      {detail === undefined ? null : <div className="stat-card__detail">{detail}</div>}
    </Card>
  );
}

export function Banner({
  title,
  children,
  tone = "info",
  action,
}: PropsWithChildren<{
  readonly title: string;
  readonly tone?: Tone;
  readonly action?: ReactNode;
}>) {
  return (
    <section className={`banner banner--${tone}`} role={tone === "critical" ? "alert" : "status"}>
      <Icon name={tone === "critical" || tone === "warning" ? "warning" : "info"} />
      <div className="banner__content">
        <strong>{title}</strong>
        <div>{children}</div>
      </div>
      {action === undefined ? null : <div className="banner__action">{action}</div>}
    </section>
  );
}

export function Tabs({
  tabs,
  active,
  onChange,
}: {
  readonly tabs: readonly string[];
  readonly active: string;
  readonly onChange: (tab: string) => void;
}) {
  return (
    <div aria-label="Section tabs" className="tabs" role="tablist">
      {tabs.map((tab) => (
        <button
          aria-selected={tab === active}
          className={tab === active ? "tab tab--active" : "tab"}
          key={tab}
          onClick={() => {
            onChange(tab);
          }}
          role="tab"
          type="button"
        >
          {tab}
        </button>
      ))}
    </div>
  );
}

export function Stepper({
  steps,
}: {
  readonly steps: readonly {
    readonly label: string;
    readonly state: "done" | "current" | "pending" | "failed";
    readonly detail?: string;
  }[];
}) {
  return (
    <ol className="stepper">
      {steps.map((step, index) => (
        <li className={`stepper__item stepper__item--${step.state}`} key={`${index}-${step.label}`}>
          <span className="stepper__marker">
            {step.state === "done" ? <Icon name="check" /> : index + 1}
          </span>
          <span className="stepper__copy">
            <strong>{step.label}</strong>
            {step.detail === undefined ? null : <small>{step.detail}</small>}
          </span>
        </li>
      ))}
    </ol>
  );
}

export function DetailList({
  items,
}: {
  readonly items: readonly {readonly label: string; readonly value: ReactNode}[];
}) {
  return (
    <dl className="detail-list">
      {items.map((item) => (
        <div className="detail-list__row" key={item.label}>
          <dt>{item.label}</dt>
          <dd>{item.value}</dd>
        </div>
      ))}
    </dl>
  );
}

export function Timeline({
  items,
}: {
  readonly items: readonly {
    readonly title: string;
    readonly time: string;
    readonly detail?: string;
    readonly tone?: Tone;
  }[];
}) {
  return (
    <ol className="timeline">
      {items.map((item) => (
        <li
          className={`timeline__item timeline__item--${item.tone ?? "neutral"}`}
          key={`${item.time}-${item.title}`}
        >
          <span aria-hidden="true" className="timeline__dot" />
          <div>
            <div className="timeline__header">
              <strong>{item.title}</strong>
              <time>{item.time}</time>
            </div>
            {item.detail === undefined ? null : <p>{item.detail}</p>}
          </div>
        </li>
      ))}
    </ol>
  );
}

export function Dialog({
  open,
  title,
  description,
  children,
  confirmLabel = "Confirm",
  danger = false,
  onClose,
  onConfirm,
}: PropsWithChildren<{
  readonly open: boolean;
  readonly title: string;
  readonly description?: string;
  readonly confirmLabel?: string;
  readonly danger?: boolean;
  readonly onClose: () => void;
  readonly onConfirm: () => void;
}>) {
  const titleId = useId();
  const descriptionId = useId();
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const previouslyFocusedRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (!open) return;
    previouslyFocusedRef.current =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    closeButtonRef.current?.focus();

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("keydown", handleKeyDown);
      previouslyFocusedRef.current?.focus();
    };
  }, [onClose, open]);

  if (!open) return null;
  return (
    <div className="dialog-backdrop" role="presentation">
      <section
        aria-describedby={description === undefined ? undefined : descriptionId}
        aria-labelledby={titleId}
        aria-modal="true"
        className="dialog"
        role="dialog"
      >
        <header className="dialog__header">
          <div>
            <h2 id={titleId}>{title}</h2>
            {description === undefined ? null : <p id={descriptionId}>{description}</p>}
          </div>
          <IconButton icon="close" label="Close dialog" onClick={onClose} ref={closeButtonRef} />
        </header>
        <div className="dialog__body">{children}</div>
        <footer className="dialog__footer">
          <Button onClick={onClose} variant="text">
            Cancel
          </Button>
          <Button onClick={onConfirm} variant={danger ? "danger" : "filled"}>
            {confirmLabel}
          </Button>
        </footer>
      </section>
    </div>
  );
}

export function SideSheet({
  open,
  title,
  subtitle,
  children,
  onClose,
}: PropsWithChildren<{
  readonly open: boolean;
  readonly title: string;
  readonly subtitle?: string;
  readonly onClose: () => void;
}>) {
  const titleId = useId();
  const closeButtonRef = useRef<HTMLButtonElement>(null);
  const previouslyFocusedRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (!open) return;
    previouslyFocusedRef.current =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    closeButtonRef.current?.focus();

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("keydown", handleKeyDown);
      previouslyFocusedRef.current?.focus();
    };
  }, [onClose, open]);

  if (!open) return null;
  return (
    <div className="sheet-backdrop" role="presentation">
      <div aria-labelledby={titleId} aria-modal="true" className="side-sheet" role="dialog">
        <header className="side-sheet__header">
          <div>
            <h2 id={titleId}>{title}</h2>
            {subtitle === undefined ? null : <p>{subtitle}</p>}
          </div>
          <IconButton icon="close" label="Close panel" onClick={onClose} ref={closeButtonRef} />
        </header>
        <div className="side-sheet__body">{children}</div>
      </div>
    </div>
  );
}

export function Menu({
  label,
  button,
  children,
}: PropsWithChildren<{readonly label: string; readonly button: ReactNode}>) {
  const [open, setOpen] = useState(false);
  return (
    <div className="menu-wrap">
      <span
        onClick={() => {
          setOpen((value) => !value);
        }}
        role="presentation"
      >
        {button}
      </span>
      {open ? (
        <div aria-label={label} className="menu-popover" role="menu">
          {children}
        </div>
      ) : null}
    </div>
  );
}

export function EmptyState({
  icon = "info",
  title,
  description,
  action,
}: {
  readonly icon?: string;
  readonly title: string;
  readonly description: string;
  readonly action?: ReactNode;
}) {
  return (
    <section className="empty-state">
      <span className="empty-state__icon">
        <Icon name={icon} />
      </span>
      <h2>{title}</h2>
      <p>{description}</p>
      {action === undefined ? null : <div>{action}</div>}
    </section>
  );
}
