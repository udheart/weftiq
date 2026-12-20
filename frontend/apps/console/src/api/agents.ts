import { apiRequest } from "./client";

export type AgentStatus = "online" | "busy" | "offline";

export interface AgentView {
  id: string;
  username: string;
  email: string | null;
  displayName: string;
  avatarUrl: string | null;
  role: string;
  onlineStatus: AgentStatus;
  maxConcurrentChats: number;
  enabled: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateAgentPayload {
  username: string;
  email?: string;
  password: string;
  displayName: string;
  role?: string;
  maxConcurrentChats?: number;
}

export function listAgents(): Promise<AgentView[]> {
  return apiRequest<AgentView[]>("/api/v1/agents");
}

export function createAgent(payload: CreateAgentPayload): Promise<AgentView> {
  return apiRequest<AgentView>("/api/v1/agents", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export function updateAgentStatus(id: string, onlineStatus: AgentStatus): Promise<AgentView> {
  return apiRequest<AgentView>(`/api/v1/agents/${id}/status`, {
    method: "PATCH",
    body: JSON.stringify({ onlineStatus }),
  });
}

export function updateAgentEnabled(id: string, enabled: boolean): Promise<AgentView> {
  return apiRequest<AgentView>(`/api/v1/agents/${id}/enabled`, {
    method: "PATCH",
    body: JSON.stringify({ enabled }),
  });
}

export function resetAgentPassword(id: string, newPassword: string): Promise<void> {
  return apiRequest<void>(`/api/v1/agents/${id}/password`, {
    method: "PATCH",
    body: JSON.stringify({ newPassword }),
  });
}
