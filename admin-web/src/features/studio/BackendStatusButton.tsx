import {useCallback, useEffect, useRef, useState} from "react";
import {useStudio} from "./StudioContext";

type BackendConnection = "checking" | "connected" | "disconnected";

const STATUS_INTERVAL_MS = 30_000;
const STATUS_TIMEOUT_MS = 5_000;

function backendStatusUrl(): string {
  const value: unknown = import.meta.env.VITE_API_BASE_URL;
  const baseUrl = (typeof value === "string" ? value : "").replace(/\/$/, "");
  const path = "/v1/status?clientProtocolVersion=1";
  return baseUrl === "" ? path : `${baseUrl}${path}`;
}

export function BackendStatusButton() {
  const {t} = useStudio();
  const [connection, setConnection] = useState<BackendConnection>("checking");
  const requestSequence = useRef(0);

  const checkConnection = useCallback(async () => {
    const requestId = ++requestSequence.current;
    const controller = new AbortController();
    const timeout = window.setTimeout(() => {
      controller.abort();
    }, STATUS_TIMEOUT_MS);
    try {
      const response = await fetch(backendStatusUrl(), {
        cache: "no-store",
        headers: {Accept: "application/json"},
        signal: controller.signal,
      });
      if (requestId === requestSequence.current) {
        const mediaType = response.headers.get("Content-Type")?.toLowerCase() ?? "";
        setConnection(
          response.ok && mediaType.includes("application/json") ? "connected" : "disconnected",
        );
      }
    } catch {
      if (requestId === requestSequence.current) setConnection("disconnected");
    } finally {
      window.clearTimeout(timeout);
    }
  }, []);

  useEffect(() => {
    const initialCheck = window.setTimeout(() => {
      void checkConnection();
    }, 0);
    const interval = window.setInterval(() => {
      void checkConnection();
    }, STATUS_INTERVAL_MS);
    const handleOnline = () => {
      setConnection("checking");
      void checkConnection();
    };
    const handleOffline = () => {
      setConnection("disconnected");
    };
    window.addEventListener("online", handleOnline);
    window.addEventListener("offline", handleOffline);
    return () => {
      window.clearTimeout(initialCheck);
      window.clearInterval(interval);
      window.removeEventListener("online", handleOnline);
      window.removeEventListener("offline", handleOffline);
    };
  }, [checkConnection]);

  const label = t(`status.backend.${connection}`);
  return (
    <button
      aria-label={`${t("status.backend")}: ${label}`}
      className={`topbar-status topbar-status--${connection}`}
      onClick={() => {
        setConnection("checking");
        void checkConnection();
      }}
      title={t("status.backend.refresh")}
      type="button"
    >
      <span aria-hidden="true" className="topbar-status__dot" />
      <span>{label}</span>
    </button>
  );
}
