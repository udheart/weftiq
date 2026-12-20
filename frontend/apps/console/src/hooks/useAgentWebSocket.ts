import { useEffect, useRef } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { listConversationMessages, type MessageView } from "../api/conversations";
import { notifyVisitorMessage } from "../lib/notification";
import { useWorkspaceStore } from "../stores/useWorkspaceStore";

interface WsFrame {
  type: string;
  data?: unknown;
}

interface MessageStatusData {
  messageId: string;
  conversationId: string;
  deliveryStatus: "pending" | "sent" | "failed";
  failureReason: string | null;
}

interface WsErrorData {
  code?: string;
  message?: string;
}

interface TypingFrameData {
  conversationId?: string;
  senderType?: string;
  typing?: boolean;
}

interface ReadFrameData {
  conversationId?: string;
  reader?: string;
  readSeq?: number;
}

/**
 * 坐席端实时 WebSocket 维护钩子：使用 JWT 令牌建连，支持自动心跳、指数退避重连及断线增量补拉。
 */
export function useAgentWebSocket(token: string | null) {
  const queryClient = useQueryClient();
  const setWsState = useWorkspaceStore((state) => state.setWsState);
  const upsertMessage = useWorkspaceStore((state) => state.upsertMessage);
  const updateMessageStatus = useWorkspaceStore((state) => state.updateMessageStatus);
  const setConversationMessages = useWorkspaceStore((state) => state.setConversationMessages);
  const clearAuthSession = useWorkspaceStore((state) => state.clearAuthSession);
  const setVisitorTyping = useWorkspaceStore((state) => state.setVisitorTyping);
  const setVisitorReadSeq = useWorkspaceStore((state) => state.setVisitorReadSeq);
  const setSendTypingFrame = useWorkspaceStore((state) => state.setSendTypingFrame);
  const hasConnectedOnceRef = useRef(false);

  useEffect(() => {
    if (!token) {
      hasConnectedOnceRef.current = false;
      setWsState("disconnected");
      return;
    }

    let disposed = false;
    let authRejected = false;
    let socket: WebSocket | null = null;
    let heartbeatTimer: number | null = null;
    let reconnectTimer: number | null = null;
    let reconnectAttempt = 0;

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

    const syncActiveConversationDelta = async () => {
      const { activeConversationId, messagesByConversation } = useWorkspaceStore.getState();
      if (!activeConversationId) return;
      const list = messagesByConversation[activeConversationId] ?? [];
      const lastSeq = list.length > 0 ? list[list.length - 1].seq : 0;
      try {
        const delta = await listConversationMessages(activeConversationId, lastSeq);
        if (delta.length > 0) {
          setConversationMessages(activeConversationId, delta);
        }
      } catch {
        // 忽略临时补拉失败，下一次重连或点击会重试
      }
    };

    const connect = () => {
      if (disposed || authRejected) return;
      setWsState("connecting");

      const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
      const url = `${protocol}//${window.location.host}/ws/agent?token=${encodeURIComponent(token)}`;
      socket = new WebSocket(url);

      socket.onopen = () => {
        if (disposed) return;
        reconnectAttempt = 0;
        setWsState("connected");
        setSendTypingFrame((conversationId, typing) => {
          if (socket && socket.readyState === WebSocket.OPEN) {
            socket.send(JSON.stringify({ type: "typing", conversationId, typing }));
          }
        });
        void queryClient.invalidateQueries({ queryKey: ["conversations"] });
        if (hasConnectedOnceRef.current) {
          void syncActiveConversationDelta();
        }
        hasConnectedOnceRef.current = true;

        heartbeatTimer = window.setInterval(() => {
          if (socket && socket.readyState === WebSocket.OPEN) {
            socket.send(JSON.stringify({ type: "ping" }));
          }
        }, 25_000);
      };

      socket.onmessage = (event) => {
        try {
          const frame = JSON.parse(String(event.data)) as WsFrame;
          if (frame.type === "message.created" && frame.data) {
            const incoming = frame.data as MessageView;
            upsertMessage(incoming);
            if (incoming.senderType === "visitor") {
              setVisitorTyping(incoming.conversationId, false);
              notifyVisitorMessage(incoming.content || "[新附件消息]");
            }
            void queryClient.invalidateQueries({ queryKey: ["conversations"] });
            void queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
          } else if (frame.type === "message.status_updated" && frame.data) {
            const statusData = frame.data as MessageStatusData;
            updateMessageStatus(
              statusData.conversationId,
              statusData.messageId,
              statusData.deliveryStatus,
              statusData.failureReason,
            );
          } else if (frame.type === "typing" && frame.data) {
            const typingData = frame.data as TypingFrameData;
            if (typingData.senderType === "visitor" && typingData.conversationId) {
              setVisitorTyping(typingData.conversationId, Boolean(typingData.typing));
            }
          } else if (frame.type === "conversation.read" && frame.data) {
            const readData = frame.data as ReadFrameData;
            if (readData.reader === "visitor" && readData.conversationId) {
              setVisitorReadSeq(readData.conversationId, Number(readData.readSeq ?? 0));
              void queryClient.invalidateQueries({ queryKey: ["conversations"] });
            }
          } else if (frame.type === "conversation.updated") {
            void queryClient.invalidateQueries({ queryKey: ["conversations"] });
          } else if (frame.type === "error" && frame.data) {
            const err = frame.data as WsErrorData;
            if (err.code === "UNAUTHORIZED" || err.code === "AGENT_DISABLED") {
              authRejected = true;
              clearAuthSession(err.message ?? "登录态已失效，请重新登录");
            }
          }
        } catch {
          // 忽略无法解析的帧
        }
      };

      socket.onclose = () => {
        clearTimers();
        setSendTypingFrame(null);
        if (disposed || authRejected) return;
        setWsState("disconnected");
        const delayMs = Math.min(1000 * 2 ** reconnectAttempt, 15_000);
        reconnectAttempt += 1;
        reconnectTimer = window.setTimeout(connect, delayMs);
      };

      socket.onerror = () => {
        socket?.close();
      };
    };

    connect();

    return () => {
      disposed = true;
      clearTimers();
      socket?.close();
      setSendTypingFrame(null);
      setWsState("disconnected");
    };
  }, [
    clearAuthSession,
    queryClient,
    setConversationMessages,
    setSendTypingFrame,
    setVisitorReadSeq,
    setVisitorTyping,
    setWsState,
    token,
    updateMessageStatus,
    upsertMessage,
  ]);
}
