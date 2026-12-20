import { render } from "preact";
import { useEffect, useRef, useState } from "preact/hooks";

export interface WeftiqWidgetOptions {
  title?: string;
  welcome?: string;
  serverUrl?: string;
  channelKey?: string;
  visitorUid?: string;
  visitorName?: string;
}

interface WidgetMessage {
  id: string;
  clientMsgId?: string | null;
  seq: number;
  senderType: "visitor" | "agent" | "ai" | "system";
  msgType?: string;
  content: string;
  payload?: Record<string, unknown> | null;
  pending?: boolean;
  createdAt?: string | null;
}

interface ActiveConversationResponse {
  conversationId: string | null;
  status: string | null;
  lastSeq: number;
  unreadAgentCount?: number;
  messages: Array<{
    id: string;
    clientMsgId?: string | null;
    seq: number;
    senderType: "visitor" | "agent" | "ai" | "system";
    msgType?: string;
    content: string | null;
    payload?: Record<string, unknown> | null;
    createdAt?: string | null;
  }>;
}

const WIDGET_STYLES = `
  :host {
    position: fixed;
    right: 24px;
    bottom: 24px;
    z-index: 2147483000;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    box-sizing: border-box;
  }
  *, *::before, *::after {
    box-sizing: border-box;
  }
  .root {
    display: flex;
    flex-direction: column;
    align-items: flex-end;
  }
  .launcher {
    position: relative;
    border: none;
    border-radius: 9999px;
    background: #0f172a;
    color: #ffffff;
    padding: 12px 20px;
    font-size: 14px;
    font-weight: 600;
    cursor: pointer;
    box-shadow: 0 12px 28px rgba(15, 23, 42, 0.24);
    transition: transform 0.15s ease, background 0.15s ease;
  }
  .launcher:hover {
    background: #1e293b;
    transform: translateY(-1px);
  }
  .badge {
    position: absolute;
    top: -6px;
    right: -4px;
    min-width: 20px;
    height: 20px;
    padding: 0 6px;
    border-radius: 9999px;
    background: #e11d48;
    color: #ffffff;
    font-size: 11px;
    font-weight: 700;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  .panel {
    width: 360px;
    height: 490px;
    margin-bottom: 12px;
    border-radius: 16px;
    border: 1px solid #e2e8f0;
    background: #ffffff;
    box-shadow: 0 24px 48px rgba(15, 23, 42, 0.18);
    display: flex;
    flex-direction: column;
    overflow: hidden;
  }
  .header {
    background: #0f172a;
    color: #ffffff;
    padding: 14px 16px;
    display: flex;
    align-items: center;
    justify-content: space-between;
  }
  .title {
    font-size: 14px;
    font-weight: 600;
  }
  .conn {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 11px;
    color: #cbd5e1;
  }
  .dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: #94a3b8;
  }
  .dot.ok { background: #10b981; }
  .dot.warn { background: #f59e0b; }
  .messages {
    flex: 1;
    overflow-y: auto;
    padding: 14px;
    background: #f8fafc;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }
  .welcome {
    background: #ffffff;
    border: 1px solid #e2e8f0;
    border-radius: 12px;
    padding: 10px 12px;
    font-size: 13px;
    color: #475569;
    line-height: 1.5;
  }
  .row {
    display: flex;
    flex-direction: column;
  }
  .row.visitor { align-items: flex-end; }
  .row.agent { align-items: flex-start; }
  .bubble {
    max-width: 82%;
    padding: 9px 13px;
    border-radius: 14px;
    font-size: 13px;
    line-height: 1.5;
    white-space: pre-wrap;
    word-break: break-word;
  }
  .row.visitor .bubble {
    background: #0f172a;
    color: #ffffff;
    border-bottom-right-radius: 4px;
  }
  .row.agent .bubble {
    background: #ffffff;
    color: #0f172a;
    border: 1px solid #e2e8f0;
    border-bottom-left-radius: 4px;
  }
  .meta {
    margin-top: 3px;
    font-size: 10px;
    color: #94a3b8;
    padding: 0 2px;
  }
  .error {
    background: #fff1f2;
    color: #be123c;
    font-size: 12px;
    padding: 6px 12px;
    border-top: 1px solid #ffe4e6;
  }
  .composer {
    display: flex;
    gap: 8px;
    padding: 10px 12px;
    border-top: 1px solid #e2e8f0;
    background: #ffffff;
  }
  .input {
    flex: 1;
    border: 1px solid #cbd5e1;
    border-radius: 10px;
    padding: 8px 10px;
    font-size: 13px;
    outline: none;
    font-family: inherit;
  }
  .input:focus {
    border-color: #0f172a;
  }
  .send {
    border: none;
    border-radius: 10px;
    background: #0f172a;
    color: #ffffff;
    padding: 0 14px;
    font-size: 13px;
    font-weight: 500;
    cursor: pointer;
  }
  .send:disabled {
    opacity: 0.4;
    cursor: not-allowed;
  }
  .attach {
    border: 1px solid #cbd5e1;
    border-radius: 10px;
    background: #ffffff;
    color: #475569;
    padding: 0 10px;
    font-size: 14px;
    cursor: pointer;
  }
  .attach:disabled {
    opacity: 0.4;
    cursor: not-allowed;
  }
  .img-msg {
    max-width: 210px;
    max-height: 180px;
    border-radius: 8px;
    display: block;
    cursor: pointer;
  }
  .file-link {
    color: inherit;
    text-decoration: underline;
    font-size: 12px;
    word-break: break-all;
  }
`;

function resolveVisitorUid(channelKey: string, explicit?: string): string {
  if (explicit && explicit.trim()) {
    return explicit.trim();
  }
  const storageKey = `weftiq_visitor_uid_${channelKey}`;
  try {
    const saved = localStorage.getItem(storageKey);
    if (saved) return saved;
    const generated = `v_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 8)}`;
    localStorage.setItem(storageKey, generated);
    return generated;
  } catch {
    return `v_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 8)}`;
  }
}

function resolveHttpBase(serverUrl?: string): string {
  if (!serverUrl || !serverUrl.trim()) {
    return "";
  }
  return serverUrl.trim().replace(/\/+$/, "");
}

function resolveMediaUrl(serverUrl: string | undefined, rawUrl: string): string {
  if (/^https?:\/\//i.test(rawUrl)) {
    return rawUrl;
  }
  const base = resolveHttpBase(serverUrl);
  return base ? `${base}${rawUrl.startsWith("/") ? "" : "/"}${rawUrl}` : rawUrl;
}

function resolveWsUrl(serverUrl: string | undefined, channelKey: string, visitorUid: string): string {
  const query = `channelKey=${encodeURIComponent(channelKey)}&visitorUid=${encodeURIComponent(visitorUid)}`;
  if (serverUrl && serverUrl.trim()) {
    const clean = serverUrl.trim().replace(/\/+$/, "").replace(/^http/i, "ws");
    return `${clean}/ws/visitor?${query}`;
  }
  const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
  return `${protocol}//${window.location.host}/ws/visitor?${query}`;
}

function mergeMessages(current: WidgetMessage[], incoming: WidgetMessage[]): WidgetMessage[] {
  const result = [...current];
  for (const item of incoming) {
    const idxById = result.findIndex((m) => m.id === item.id);
    if (idxById >= 0) {
      result[idxById] = { ...result[idxById], ...item, pending: false };
      continue;
    }
    if (item.clientMsgId) {
      const idxByClient = result.findIndex((m) => m.clientMsgId === item.clientMsgId);
      if (idxByClient >= 0) {
        result[idxByClient] = { ...result[idxByClient], ...item, pending: false };
        continue;
      }
    }
    result.push(item);
  }
  return result.sort((a, b) => a.seq - b.seq);
}

function WidgetApp({
  title,
  welcome,
  serverUrl,
  channelKey,
  visitorUid,
  visitorName,
}: {
  title: string;
  welcome: string;
  serverUrl?: string;
  channelKey: string;
  visitorUid: string;
  visitorName?: string;
}) {
  const [open, setOpen] = useState(false);
  const [resolvedTitle, setResolvedTitle] = useState(title);
  const [resolvedWelcome, setResolvedWelcome] = useState(welcome);
  const [wsStatus, setWsStatus] = useState<"disconnected" | "connecting" | "connected">("disconnected");
  const [messages, setMessages] = useState<WidgetMessage[]>([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [draft, setDraft] = useState("");
  const [uploading, setUploading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [agentTyping, setAgentTyping] = useState(false);
  const [agentReadSeq, setAgentReadSeq] = useState(0);

  const openRef = useRef(open);
  openRef.current = open;
  const socketRef = useRef<WebSocket | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const listBottomRef = useRef<HTMLDivElement | null>(null);
  const lastSeqRef = useRef(0);
  const conversationIdRef = useRef<string | null>(null);
  const typingClearTimerRef = useRef<number | null>(null);
  const lastTypingSentRef = useRef(0);

  const emitVisitorRead = () => {
    const ws = socketRef.current;
    if (!ws || ws.readyState !== WebSocket.OPEN || !conversationIdRef.current) return;
    ws.send(JSON.stringify({ type: "conversation.read", conversationId: conversationIdRef.current }));
  };

  const syncHistory = async (afterSeq = 0) => {
    try {
      const base = resolveHttpBase(serverUrl);
      const url = `${base}/api/v1/widget/conversations/active?channelKey=${encodeURIComponent(channelKey)}&visitorUid=${encodeURIComponent(visitorUid)}&afterSeq=${afterSeq}`;
      const res = await fetch(url);
      if (!res.ok) return;
      const data = (await res.json()) as ActiveConversationResponse;
      if (data.conversationId) {
        conversationIdRef.current = data.conversationId;
      }
      if (data.unreadAgentCount === 0 && data.lastSeq > 0) {
        setAgentReadSeq((prev) => Math.max(prev, data.lastSeq));
      }
      if (data.messages && data.messages.length > 0) {
        const mapped: WidgetMessage[] = data.messages.map((m) => ({
          id: m.id,
          clientMsgId: m.clientMsgId,
          seq: m.seq,
          senderType: m.senderType,
          msgType: m.msgType ?? "text",
          content: m.content ?? "",
          payload: m.payload ?? null,
          createdAt: m.createdAt,
        }));
        setMessages((prev) => {
          const next = mergeMessages(prev, mapped);
          const maxSeq = next.reduce((acc, cur) => (cur.seq > acc ? cur.seq : acc), 0);
          lastSeqRef.current = maxSeq;
          return next;
        });
      }
    } catch {
      // 网络暂不可用时等待重连补偿
    }
  };

  useEffect(() => {
    let disposed = false;
    let heartbeatTimer: number | null = null;
    let reconnectTimer: number | null = null;
    let attempt = 0;

    void syncHistory(0);

    // 尝试从服务端拉取该渠道的最新名称与欢迎语配置
    void fetch(`${resolveHttpBase(serverUrl)}/api/v1/widget/config?channelKey=${encodeURIComponent(channelKey)}`)
      .then((res) => (res.ok ? res.json() : null))
      .then((cfg: { channelName?: string; welcome?: string } | null) => {
        if (!cfg || disposed) return;
        if (cfg.channelName && title === "织脉在线客服") {
          setResolvedTitle(cfg.channelName);
        }
        if (cfg.welcome && welcome === "您好，欢迎咨询织脉客服，请问有什么可以帮您？") {
          setResolvedWelcome(cfg.welcome);
        }
      })
      .catch(() => {});

    const clearTimers = () => {
      if (heartbeatTimer !== null) {
        window.clearInterval(heartbeatTimer);
        heartbeatTimer = null;
      }
      if (reconnectTimer !== null) {
        window.clearTimeout(reconnectTimer);
        reconnectTimer = null;
      }
    };

    const connect = () => {
      if (disposed) return;
      setWsStatus("connecting");
      const ws = new WebSocket(resolveWsUrl(serverUrl, channelKey, visitorUid));
      socketRef.current = ws;

      ws.onopen = () => {
        if (disposed) return;
        attempt = 0;
        setWsStatus("connected");
        setErrorMsg(null);
        if (lastSeqRef.current > 0) {
          void syncHistory(lastSeqRef.current);
        }
        heartbeatTimer = window.setInterval(() => {
          if (ws.readyState === WebSocket.OPEN) {
            ws.send(JSON.stringify({ type: "ping" }));
          }
        }, 25_000);
      };

      ws.onmessage = (event) => {
        try {
          const frame = JSON.parse(String(event.data)) as { type: string; data?: Record<string, unknown> };
          if (frame.type === "message.ack" && frame.data) {
            const ack = frame.data;
            if (ack.conversationId) {
              conversationIdRef.current = String(ack.conversationId);
            }
            const seq = Number(ack.seq ?? 0);
            if (seq > lastSeqRef.current) lastSeqRef.current = seq;
            setMessages((prev) =>
              prev.map((m) =>
                m.clientMsgId && m.clientMsgId === ack.clientMsgId
                  ? {
                      ...m,
                      id: String(ack.messageId ?? m.id),
                      seq,
                      pending: false,
                      createdAt: ack.createdAt ? String(ack.createdAt) : m.createdAt,
                    }
                  : m,
              ),
            );
          } else if (frame.type === "message.created" && frame.data) {
            const raw = frame.data;
            if (raw.conversationId) {
              conversationIdRef.current = String(raw.conversationId);
            }
            const incoming: WidgetMessage = {
              id: String(raw.id),
              clientMsgId: raw.clientMsgId ? String(raw.clientMsgId) : null,
              seq: Number(raw.seq ?? lastSeqRef.current + 1),
              senderType: (raw.senderType as WidgetMessage["senderType"]) ?? "agent",
              msgType: raw.msgType ? String(raw.msgType) : "text",
              content: String(raw.content ?? ""),
              payload: (raw.payload as Record<string, unknown> | null) ?? null,
              createdAt: raw.createdAt ? String(raw.createdAt) : null,
            };
            if (incoming.seq > lastSeqRef.current) lastSeqRef.current = incoming.seq;
            if (incoming.senderType !== "visitor") {
              setAgentTyping(false);
            }
            setMessages((prev) => mergeMessages(prev, [incoming]));
            if (!openRef.current && incoming.senderType !== "visitor") {
              setUnreadCount((c) => c + 1);
            } else if (openRef.current && incoming.senderType !== "visitor") {
              emitVisitorRead();
            }
          } else if (frame.type === "conversation.read" && frame.data) {
            if (frame.data.reader === "agent") {
              const readSeq = Number(frame.data.readSeq ?? 0);
              if (readSeq > 0) {
                setAgentReadSeq((prev) => Math.max(prev, readSeq));
              }
            }
          } else if (frame.type === "typing" && frame.data) {
            if (frame.data.senderType === "agent") {
              const isTyping = Boolean(frame.data.typing);
              setAgentTyping(isTyping);
              if (typingClearTimerRef.current !== null) {
                window.clearTimeout(typingClearTimerRef.current);
                typingClearTimerRef.current = null;
              }
              if (isTyping) {
                typingClearTimerRef.current = window.setTimeout(() => {
                  setAgentTyping(false);
                }, 3500);
              }
            }
          } else if (frame.type === "error" && frame.data) {
            setErrorMsg(String(frame.data.message ?? "连接或发送异常"));
          }
        } catch {
          // 忽略非法帧
        }
      };

      ws.onclose = () => {
        clearTimers();
        if (disposed) return;
        setWsStatus("disconnected");
        const delay = Math.min(1000 * 2 ** attempt, 15_000);
        attempt += 1;
        reconnectTimer = window.setTimeout(connect, delay);
      };

      ws.onerror = () => {
        ws.close();
      };
    };

    connect();

    return () => {
      disposed = true;
      clearTimers();
      if (typingClearTimerRef.current !== null) {
        window.clearTimeout(typingClearTimerRef.current);
      }
      socketRef.current?.close();
    };
  }, [channelKey, serverUrl, visitorUid]);

  useEffect(() => {
    if (open) {
      setUnreadCount(0);
      emitVisitorRead();
      listBottomRef.current?.scrollIntoView({ behavior: "smooth" });
    }
  }, [open, messages.length, agentTyping]);

  const handleDraftInput = (value: string) => {
    setDraft(value);
    const ws = socketRef.current;
    if (!ws || ws.readyState !== WebSocket.OPEN || !value.trim()) return;
    const now = Date.now();
    if (now - lastTypingSentRef.current >= 2000) {
      lastTypingSentRef.current = now;
      ws.send(
        JSON.stringify({
          type: "typing",
          conversationId: conversationIdRef.current,
          typing: true,
        }),
      );
    }
  };

  const handleSend = () => {
    const content = draft.trim();
    if (!content) return;
    const ws = socketRef.current;
    if (!ws || ws.readyState !== WebSocket.OPEN) {
      setErrorMsg("连接尚未就绪，请稍后重试");
      return;
    }

    const clientMsgId = `w_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
    const optimistic: WidgetMessage = {
      id: clientMsgId,
      clientMsgId,
      seq: lastSeqRef.current + 0.5,
      senderType: "visitor",
      content,
      pending: true,
    };

    setMessages((prev) => [...prev, optimistic]);
    setDraft("");
    setErrorMsg(null);
    lastTypingSentRef.current = 0;
    ws.send(
      JSON.stringify({
        type: "message.send",
        clientMsgId,
        msgType: "text",
        content,
        displayName: visitorName,
      }),
    );
  };

  const handleFileUpload = async (file: File) => {
    const ws = socketRef.current;
    if (!ws || ws.readyState !== WebSocket.OPEN) {
      setErrorMsg("连接尚未就绪，请稍后重试");
      return;
    }
    setUploading(true);
    setErrorMsg(null);
    try {
      const formData = new FormData();
      formData.append("file", file);
      const base = resolveHttpBase(serverUrl);
      const res = await fetch(`${base}/api/v1/widget/upload?channelKey=${encodeURIComponent(channelKey)}`, {
        method: "POST",
        body: formData,
      });
      if (!res.ok) {
        let msg = "上传失败";
        try {
          const err = (await res.json()) as { message?: string };
          if (err.message) msg = err.message;
        } catch {
          // 忽略非 JSON 错误体
        }
        setErrorMsg(msg);
        return;
      }
      const stored = (await res.json()) as {
        url: string;
        fileName: string;
        mimeType: string;
        sizeBytes: number;
        image: boolean;
      };
      const clientMsgId = `w_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
      const msgType = stored.image ? "image" : "file";
      const content = stored.image ? "[图片]" : stored.fileName;
      const payload = {
        url: stored.url,
        fileName: stored.fileName,
        sizeBytes: stored.sizeBytes,
        mimeType: stored.mimeType,
      };
      setMessages((prev) => [
        ...prev,
        {
          id: clientMsgId,
          clientMsgId,
          seq: lastSeqRef.current + 0.5,
          senderType: "visitor",
          msgType,
          content,
          payload,
          pending: true,
        },
      ]);
      ws.send(
        JSON.stringify({
          type: "message.send",
          clientMsgId,
          msgType,
          content,
          payload,
          displayName: visitorName,
        }),
      );
    } catch {
      setErrorMsg("网络异常，文件上传失败");
    } finally {
      setUploading(false);
    }
  };

  const statusText =
    wsStatus === "connected" ? "在线" : wsStatus === "connecting" ? "连接中..." : "已断开";

  return (
    <div class="root">
      {open && (
        <div class="panel">
          <div class="header">
            <span class="title">{resolvedTitle}</span>
            <span class="conn">
              <span class={`dot ${wsStatus === "connected" ? "ok" : wsStatus === "connecting" ? "warn" : ""}`} />
              {statusText}
            </span>
          </div>

          <div class="messages">
            <div class="welcome">{resolvedWelcome}</div>
            {messages.map((msg) => {
              const isVisitor = msg.senderType === "visitor";
              const isAi = msg.senderType === "ai";
              const mediaUrl =
                typeof msg.payload?.url === "string"
                  ? resolveMediaUrl(serverUrl, msg.payload.url)
                  : null;
              return (
                <div key={msg.id} class={`row ${isVisitor ? "visitor" : "agent"}`}>
                  {isAi && <div class="meta">AI 智能助手</div>}
                  <div class="bubble">
                    {msg.msgType === "image" && mediaUrl ? (
                      <a href={mediaUrl} target="_blank" rel="noreferrer">
                        <img class="img-msg" src={mediaUrl} alt={msg.content || "图片"} />
                      </a>
                    ) : msg.msgType === "file" && mediaUrl ? (
                      <a class="file-link" href={mediaUrl} target="_blank" rel="noreferrer">
                        📎 {typeof msg.payload?.fileName === "string" ? msg.payload.fileName : msg.content}
                      </a>
                    ) : (
                      msg.content
                    )}
                  </div>
                  {msg.pending ? (
                    <div class="meta">发送中...</div>
                  ) : (
                    isVisitor && <div class="meta">{msg.seq <= agentReadSeq ? "已读" : "已送达"}</div>
                  )}
                </div>
              );
            })}
            {agentTyping && (
              <div class="row agent">
                <div class="bubble" style="color:#64748b;font-size:12px;">
                  客服正在输入...
                </div>
              </div>
            )}
            <div ref={listBottomRef} />
          </div>

          {errorMsg && <div class="error">{errorMsg}</div>}

          <div class="composer">
            <input
              ref={fileInputRef}
              type="file"
              style="display:none"
              onChange={(e) => {
                const input = e.currentTarget as HTMLInputElement;
                const file = input.files?.[0];
                input.value = "";
                if (file) {
                  void handleFileUpload(file);
                }
              }}
            />
            <button
              type="button"
              class="attach"
              title="发送图片或文件"
              disabled={uploading || wsStatus !== "connected"}
              onClick={() => fileInputRef.current?.click()}
            >
              📎
            </button>
            <input
              class="input"
              type="text"
              value={draft}
              placeholder={uploading ? "正在上传文件..." : "输入您的问题，按 Enter 发送..."}
              onInput={(e) => handleDraftInput((e.target as HTMLInputElement).value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  handleSend();
                }
              }}
            />
            <button
              type="button"
              class="send"
              disabled={!draft.trim() || wsStatus !== "connected"}
              onClick={handleSend}
            >
              发送
            </button>
          </div>
        </div>
      )}

      <button type="button" class="launcher" onClick={() => setOpen((prev) => !prev)}>
        {open ? "收起对话" : "在线咨询"}
        {!open && unreadCount > 0 && <span class="badge">{unreadCount}</span>}
      </button>
    </div>
  );
}

/**
 * 挂载访客端聊天浮窗（运行在独立 Shadow DOM 中，不污染宿主页面样式）。
 */
export function mountWeftiqWidget(options: WeftiqWidgetOptions = {}) {
  const channelKey = options.channelKey?.trim() || "demo_web";
  const visitorUid = resolveVisitorUid(channelKey, options.visitorUid);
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

  render(
    <WidgetApp
      title={options.title ?? "织脉 · Weftiq 在线客服"}
      welcome={options.welcome ?? "您好，欢迎使用织脉在线客服，请问有什么可以帮您？"}
      serverUrl={options.serverUrl}
      channelKey={channelKey}
      visitorUid={visitorUid}
      visitorName={options.visitorName}
    />,
    mountNode,
  );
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
