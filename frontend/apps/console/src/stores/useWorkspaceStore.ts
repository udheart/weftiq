import { create } from "zustand";

export type AgentStatus = "online" | "busy" | "offline";

interface WorkspaceState {
  agentStatus: AgentStatus;
  activeConversationId: string | null;
  setAgentStatus: (status: AgentStatus) => void;
  setActiveConversationId: (conversationId: string | null) => void;
}

export const useWorkspaceStore = create<WorkspaceState>((set) => ({
  agentStatus: "online",
  activeConversationId: null,
  setAgentStatus: (agentStatus) => set({ agentStatus }),
  setActiveConversationId: (activeConversationId) => set({ activeConversationId }),
}));
