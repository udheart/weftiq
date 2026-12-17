import { render } from "preact";
import { useState } from "preact/hooks";

export interface WeftiqWidgetOptions {
  title?: string;
  serverUrl?: string;
  channelKey?: string;
}

const WIDGET_STYLES = `
  :host {
    position: fixed;
    right: 24px;
    bottom: 24px;
    z-index: 2147483000;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
  }
  .launcher {
    border: none;
    border-radius: 9999px;
    background: #0f172a;
    color: #ffffff;
    padding: 12px 18px;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    box-shadow: 0 10px 25px rgba(15, 23, 42, 0.2);
  }
  .panel {
    width: 340px;
    margin-bottom: 12px;
    border-radius: 16px;
    border: 1px solid #e2e8f0;
    background: #ffffff;
    box-shadow: 0 20px 40px rgba(15, 23, 42, 0.16);
    overflow: hidden;
  }
  .header {
    background: #0f172a;
    color: #ffffff;
    padding: 14px 16px;
    font-size: 14px;
    font-weight: 600;
  }
  .body {
    padding: 16px;
    font-size: 13px;
    color: #475569;
    line-height: 1.5;
  }
`;

function WidgetApp({ title }: { title: string }) {
  const [open, setOpen] = useState(false);

  return (
    <div>
      {open && (
        <div class="panel">
          <div class="header">{title}</div>
          <div class="body">
            您好，欢迎使用织脉 Weftiq 在线客服。实时消息通道将在接入 IM 网关后启用。
          </div>
        </div>
      )}
      <button type="button" class="launcher" onClick={() => setOpen((prev) => !prev)}>
        {open ? "收起对话" : "在线咨询"}
      </button>
    </div>
  );
}

export function mountWeftiqWidget(options: WeftiqWidgetOptions = {}) {
  const hostId = "weftiq-widget-host";
  let host = document.getElementById(hostId);
  if (!host) {
    host = document.createElement("div");
    host.id = hostId;
    document.body.appendChild(host);
  }

  const shadowRoot = host.shadowRoot ?? host.attachShadow({ mode: "open" });
  shadowRoot.innerHTML = "";

  const styleEl = document.createElement("style");
  styleEl.textContent = WIDGET_STYLES;
  shadowRoot.appendChild(styleEl);

  const mountNode = document.createElement("div");
  shadowRoot.appendChild(mountNode);

  render(<WidgetApp title={options.title ?? "织脉 · Weftiq"} />, mountNode);
}

declare global {
  interface Window {
    WeftiqWidget?: {
      init: typeof mountWeftiqWidget;
    };
  }
}

if (typeof window !== "undefined") {
  window.WeftiqWidget = { init: mountWeftiqWidget };
}
