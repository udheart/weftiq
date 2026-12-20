import { create } from "zustand";
import type { AgentStatus } from "../api/agents";
import type { MessageView } from "../api/conversations";

export type WsConnectionState = "disconnected" | "connecting" | "connected";

const CURRENT_AGENT_STORAGE_KEY = "weftiq_current_agent_id";

function readStoredAgentId(): string | null {
  try {
    return localStorage.getItem(CURRENT_AGENT_STORAGE_KEY);
  } catch {
    return null;
  }
}

interface WorkspaceState {
  currentAgentId: string | null;
  agentStatus: AgentStatus;
  wsState: WsConnectionState;
  activeConversationId: string | null;
  messagesByConversation: Record<string, MessageView[]>;
  setCurrentAgentId: (agentId: string | null) => void;
  setAgentStatus: (status: AgentStatus) => void;
  setWsState: (wsState: WsConnectionState) => void;
  setActiveConversationId: (conversationId: string | null) => void;
  setConversationMessages: (conversationId: string, messages: MessageView[]) => void;
  upsertMessage: (message: MessageView) => void;
  updateMessageStatus: (
    conversationId: string,
    messageId: string,
    deliveryStatus: "pending" | "sent" | "failed",
    failureReason: string | null,
  ) => void;
}

function mergeSortedMessages(existing: MessageView[], incoming: MessageView[]): MessageView[] {
  const byKey = new Map<string, MessageView>();
  for (const msg of existing) {
    byKey.set(msg.id, msg);
  }
  for (const msg of incoming) {
    byKey.set(msg.id, msg);
  }
  return Array.from(byKey.values()).sort((a, b) => a.seq - b.seq);
}

export const useWorkspaceStore = create<WorkspaceState>((set) => ({
  currentAgentId: readStoredAgentId(),
  agentStatus: "offline",
  wsState: "disconnected",
  activeConversationId: null,
  messagesByConversation: {},
  setCurrentAgentId: (currentAgentId) => {
    try {
      if (currentAgentId) {
        localStorage.setItem(CURRENT_AGENT_STORAGE_KEY, currentAgentId);
      } else {
        localStorage.removeItem(CURRENT_AGENT_STORAGE_KEY);
      }
    } catch {
      // 忽略无痕模式存储异常
    }
    set({ currentAgentId });
  },
  setAgentStatus: (agentStatus) => set({ agentStatus }),
  setWsState: (wsState) => set({ wsState }),
  setActiveConversationId: (activeConversationId) => set({ activeConversationId }),
  setConversationMessages: (conversationId, messages) =>
    set((state) => ({
      messagesByConversation: {
        ...state.messagesByConversation,
        [conversationId]: mergeSortedMessages(state.messagesByConversation[conversationId] ?? [], messages),
      },
    })),
  upsertMessage: (message) =>
    set((state) => {
      const existing = state.messagesByConversation[message.conversationId] ?? [];
      return {
        messagesByConversation: {
          ...state.messagesByConversation,
          [message.conversationId]: mergeSortedMessages(existing, [message]),
        },
      };
    }),
  updateMessageStatus: (conversationId, messageId, deliveryStatus, failureReason) =>
    set((state) => {
      const existing = state.messagesByConversation[conversationId];
      if (!existing) return state;
      return {
        messagesByConversation: {
          ...state.messagesByConversation,
          [conversationId]: existing.map((item) =>
            item.id === messageId ? { ...item, deliveryStatus, failureReason } : item,
          ),
        },
      };
    }),
}));
