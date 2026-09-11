import type {SVGProps} from "react";

type IconProps = SVGProps<SVGSVGElement> & {readonly name: string};

const paths: Readonly<Record<string, readonly string[]>> = {
  dashboard: ["M4 13h6V4H4v9Zm0 7h6v-5H4v5Zm10 0h6v-9h-6v9Zm0-16v5h6V4h-6Z"],
  trophy: [
    "M7 3h10v3h4v3c0 2.4-1.7 4.4-4 4.9A5.02 5.02 0 0 1 13 17v2h4v2H7v-2h4v-2a5.02 5.02 0 0 1-4-3.1C4.7 13.4 3 11.4 3 9V6h4V3Zm0 5H5v1c0 1.2.8 2.3 2 2.8V8Zm10 3.8c1.2-.5 2-1.6 2-2.8V8h-2v3.8Z",
  ],
  assessment: ["M4 4h16v16H4V4Zm3 3v2h10V7H7Zm0 4v2h6v-2H7Zm0 4v2h8v-2H7Z"],
  review: [
    "M4 4h11v2H6v12h12v-7h2v9H4V4Zm13.6 1.2 1.2-1.2 2.2 2.2-1.2 1.2-2.2-2.2ZM9 14.6l7.6-7.6 2.2 2.2-7.6 7.6H9v-2.2Z",
  ],
  shield: [
    "M12 2 20 5v6c0 5.2-3.4 9.8-8 11-4.6-1.2-8-5.8-8-11V5l8-3Zm0 4.2L7 8v3c0 3.5 2.1 6.8 5 7.9 2.9-1.1 5-4.4 5-7.9V8l-5-1.8Z",
  ],
  appeal: [
    "M12 3a9 9 0 1 1-8.5 6H1l3.5-4L8 9H5.6A7 7 0 1 0 12 5V3Zm-1 4h2v5.2l3.2 1.8-1 1.7-4.2-2.4V7Z",
  ],
  privacy: [
    "M12 2a5 5 0 0 1 5 5v2h2v12H5V9h2V7a5 5 0 0 1 5-5Zm3 7V7a3 3 0 1 0-6 0v2h6Zm-3 4a2 2 0 0 0-1 3.7V19h2v-2.3A2 2 0 0 0 12 13Z",
  ],
  hold: ["M5 3h14v18H5V3Zm3 4h8V5H8v2Zm0 4h8V9H8v2Zm0 4h5v-2H8v2Z"],
  support: [
    "M12 3a8 8 0 0 1 8 8v5a3 3 0 0 1-3 3h-2v-7h3v-1a6 6 0 0 0-12 0v1h3v7H7a3 3 0 0 1-3-3v-5a8 8 0 0 1 8-8Z",
  ],
  flag: ["M5 3h12l-1 4 1 4H7v10H5V3Zm2 2v4h7.4l-.5-2 .5-2H7Z"],
  power: ["M11 2h2v10h-2V2Zm-4.9 3.5 1.4 1.4A7 7 0 1 0 16.5 7l1.4-1.4A9 9 0 1 1 6.1 5.5Z"],
  settings: [
    "M10.2 2h3.6l.5 2.2 1.8 1 2.1-.7L20 7.6l-1.6 1.5v2l1.6 1.5-1.8 3.1-2.1-.7-1.8 1-.5 2.2h-3.6L9.7 16l-1.8-1-2.1.7L4 12.6l1.6-1.5v-2L4 7.6l1.8-3.1 2.1.7 1.8-1 .5-2.2ZM12 8a3 3 0 1 0 0 6 3 3 0 0 0 0-6Z",
  ],
  audit: [
    "M4 3h16v18H4V3Zm3 4h10V5H7v2Zm0 4h4V9H7v2Zm0 4h7v-2H7v2Zm9.7-2.3-1.4 1.4 1.2 1.2-2.4 2.4 1.4 1.4 2.4-2.4 1.2 1.2 1.4-1.4-3.8-3.8Z",
  ],
  gate: ["M4 4h16v16H4V4Zm3 3v10h4V7H7Zm6 0v10h4V7h-4Z"],
  evidence: ["M6 2h9l5 5v15H6V2Zm9 2.5V8h3.5L15 4.5ZM9 12v2h8v-2H9Zm0 4v2h6v-2H9Z"],
  menu: ["M3 6h18v2H3V6Zm0 5h18v2H3v-2Zm0 5h18v2H3v-2Z"],
  search: ["m20 20-4.2-4.2a7 7 0 1 0-1.4 1.4L18.6 21 20 20ZM5 10a5 5 0 1 1 10 0 5 5 0 0 1-10 0Z"],
  language: [
    "M12 2a10 10 0 1 1 0 20 10 10 0 0 1 0-20Zm-6 9h3c.1-2 .6-3.8 1.2-5.1A8 8 0 0 0 6 11Zm0 2a8 8 0 0 0 4.2 5.1C9.6 16.8 9.1 15 9 13H6Zm5 0c.2 3.1 1.1 5 1 5s.8-1.9 1-5h-2Zm0-2h2c-.2-3.1-1-5-1-5s-.8 1.9-1 5Zm3.8-5.1c.6 1.3 1.1 3.1 1.2 5.1h3a8 8 0 0 0-4.2-5.1ZM16 13c-.1 2-.6 3.8-1.2 5.1A8 8 0 0 0 19 13h-3Z",
  ],
  chevron: ["m9 5 7 7-7 7-1.4-1.4 5.6-5.6-5.6-5.6L9 5Z"],
  close: [
    "M6.4 5 5 6.4 10.6 12 5 17.6 6.4 19l5.6-5.6 5.6 5.6 1.4-1.4-5.6-5.6L19 6.4 17.6 5 12 10.6 6.4 5Z",
  ],
  more: [
    "M6 10a2 2 0 1 1 0 4 2 2 0 0 1 0-4Zm6 0a2 2 0 1 1 0 4 2 2 0 0 1 0-4Zm6 0a2 2 0 1 1 0 4 2 2 0 0 1 0-4Z",
  ],
  refresh: ["M17.7 6.3A8 8 0 1 0 20 12h-2a6 6 0 1 1-1.7-4.2L13 11h8V3l-3.3 3.3Z"],
  plus: ["M11 5h2v6h6v2h-6v6h-2v-6H5v-2h6V5Z"],
  check: ["m9.2 16.2-4.4-4.4L3.4 13.2l5.8 5.8L21 7.2l-1.4-1.4-10.4 10.4Z"],
  warning: ["M12 2 1 21h22L12 2Zm-1 7h2v6h-2V9Zm0 8h2v2h-2v-2Z"],
  info: ["M11 10h2v7h-2v-7Zm0-3h2v2h-2V7Zm1-5a10 10 0 1 1 0 20 10 10 0 0 1 0-20Z"],
  copy: ["M8 7V3h13v13h-4v5H3V7h5Zm2-2v2h7v7h2V5h-9Zm5 4H5v10h10V9Z"],
  lock: ["M12 2a5 5 0 0 1 5 5v2h2v12H5V9h2V7a5 5 0 0 1 5-5Zm3 7V7a3 3 0 1 0-6 0v2h6Z"],
  user: ["M12 2a5 5 0 1 1 0 10 5 5 0 0 1 0-10ZM4 22a8 8 0 0 1 16 0H4Z"],
  logout: ["M10 3h9v18h-9v-2h7V5h-7V3Zm-1.6 5L3 13l5.4 5L10 16.5 7.2 14H14v-2H7.2L10 9.5 8.4 8Z"],
  key: [
    "M8.5 3a5.5 5.5 0 0 1 4.9 8H22v4h-2v2h-2v2h-4.6a5.5 5.5 0 1 1-4.9-16Zm0 3a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5Z",
  ],
  arrow: ["m13 5 7 7-7 7v-4H4v-6h9V5Z"],
};

export function Icon({name, className, ...props}: IconProps) {
  const iconPaths = paths[name] ?? paths.info;
  return (
    <svg
      aria-hidden="true"
      className={className ?? "icon"}
      fill="currentColor"
      focusable="false"
      viewBox="0 0 24 24"
      {...props}
    >
      {iconPaths?.map((path) => (
        <path d={path} key={path} />
      ))}
    </svg>
  );
}
