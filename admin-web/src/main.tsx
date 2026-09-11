import {StrictMode} from "react";
import {createRoot} from "react-dom/client";
import {App} from "./app/App";
import "./styles/tokens.css";
import "./styles/global.css";
import "./styles/components.css";
import "./styles/pages.css";
import "./styles/borderless-m3.css";
import "./styles/management.css";

const root = document.getElementById("root");
if (root === null) throw new Error("Application root is missing");
createRoot(root).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
