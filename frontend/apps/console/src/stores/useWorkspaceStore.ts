import { create } from "zustand";
import type { AgentStatus, AgentView } from "../api/agents";
import { getAuthToken, setAuthToken } from "../api/client";
import type { MessageView } from "../api/conversations";

export type WsConnectionState = "disconnected" | "connecting" | "connected";

interface WorkspaceState {
  token: string | null;
  currentAgent: AgentView | null;
  authNotice: string | null;
  agentStatus: AgentStatus;
  wsState: WsConnectionState;
  activeConversationId: string | null;
  messagesByConversation: Record<string, MessageView[]>;
  typingUntilByConversation: Record<string, number>;
  visitorReadSeqByConversation: Record<string, number>;
  sendTypingFrame: ((conversationId: string, typing: boolean) => void) | null;
  setAuthSession: (token: string, agent: AgentView) => void;
  setCurrentAgent: (agent: AgentView | null) => void;
  clearAuthSession: (notice?: string) => void;
  clearAuthNotice: () => void;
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
  setVisitorTyping: (conversationId: string, typing: boolean) => void;
  setVisitorReadSeq: (conversationId: string, readSeq: number) => void;
  setSendTypingFrame: (sender: ((conversationId: string, typing: boolean) => void) | null) => void;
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
  token: getAuthToken(),
  currentAgent: null,
  authNotice: null,
  agentStatus: "offline",
  wsState: "disconnected",
  activeConversationId: null,
  messagesByConversation: {},
  typingUntilByConversation: {},
  visitorReadSeqByConversation: {},
  sendTypingFrame: null,
  setAuthSession: (token, agent) => {
    setAuthToken(token);
    set({
      token,
      currentAgent: agent,
      authNotice: null,
      agentStatus: agent.onlineStatus,
    });
  },
  setCurrentAgent: (agent) =>
    set((state) => ({
      currentAgent: agent,
      agentStatus: agent ? agent.onlineStatus : state.agentStatus,
    })),
  clearAuthSession: (notice) => {
    setAuthToken(null);
    set({
      token: null,
      currentAgent: null,
      authNotice: notice ?? null,
      agentStatus: "offline",
      wsState: "disconnected",
      activeConversationId: null,
      messagesByConversation: {},
      typingUntilByConversation: {},
      visitorReadSeqByConversation: {},
      sendTypingFrame: null,
    });
  },
  clearAuthNotice: () => set({ authNotice: null }),
  setAgentStatus: (agentStatus) =>
    set((state) => ({
      agentStatus,
      currentAgent: state.currentAgent ? { ...state.currentAgent, onlineStatus: agentStatus } : null,
    })),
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
  setVisitorTyping: (conversationId, typing) =>
    set((state) => {
      const next = { ...state.typingUntilByConversation };
      if (typing) {
        next[conversationId] = Date.now() + 3500;
      } else {
        delete next[conversationId];
      }
      return { typingUntilByConversation: next };
    }),
  setVisitorReadSeq: (conversationId, readSeq) =>
    set((state) => ({
      visitorReadSeqByConversation: {
        ...state.visitorReadSeqByConversation,
        [conversationId]: Math.max(state.visitorReadSeqByConversation[conversationId] ?? 0, readSeq),
      },
    })),
  setSendTypingFrame: (sendTypingFrame) => set({ sendTypingFrame }),
}));
