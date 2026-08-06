/**
 * Status must not rely on colour alone (ticket 2340).
 */
export type StatusKind =
  | "success"
  | "info"
  | "warning"
  | "error"
  | "connection_good"
  | "connection_degraded"
  | "connection_poor";

export interface StatusPresentation {
  kind: StatusKind;
  iconToken: string;
  textLabelKey: string;
  colourToken: string;
  patternToken?: string;
}

const TABLE: Record<StatusKind, StatusPresentation> = {
  success: {
    kind: "success",
    iconToken: "icon.check",
    textLabelKey: "status.success",
    colourToken: "md-success",
  },
  info: {kind: "info", iconToken: "icon.info", textLabelKey: "status.info", colourToken: "md-info"},
  warning: {
    kind: "warning",
    iconToken: "icon.warning",
    textLabelKey: "status.warning",
    colourToken: "md-warning",
    patternToken: "pattern.diagonal",
  },
  error: {
    kind: "error",
    iconToken: "icon.error",
    textLabelKey: "status.error",
    colourToken: "md-error",
    patternToken: "pattern.cross",
  },
  connection_good: {
    kind: "connection_good",
    iconToken: "icon.signal_3",
    textLabelKey: "status.connection_good",
    colourToken: "md-success",
  },
  connection_degraded: {
    kind: "connection_degraded",
    iconToken: "icon.signal_2",
    textLabelKey: "status.connection_degraded",
    colourToken: "md-warning",
    patternToken: "pattern.dots",
  },
  connection_poor: {
    kind: "connection_poor",
    iconToken: "icon.signal_1",
    textLabelKey: "status.connection_poor",
    colourToken: "md-error",
    patternToken: "pattern.sparse",
  },
};

export function presentation(kind: StatusKind): StatusPresentation {
  return TABLE[kind];
}

export function allProvideNonColorCue(): boolean {
  return (Object.keys(TABLE) as StatusKind[]).every((k) => {
    const p = TABLE[k];
    return Boolean(p.iconToken && p.textLabelKey);
  });
}
