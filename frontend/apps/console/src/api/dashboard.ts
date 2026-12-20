import { apiRequest } from "./client";

export interface DashboardOverview {
  todayConversations: number;
  todayResolved: number;
  openConversations: number;
  queuedConversations: number;
  botConversations: number;
  onlineAgents: number;
  busyAgents: number;
  totalAgents: number;
  enabledChannels: number;
  todayMessages: number;
  todayAiInteractions: number;
  todayAiAdopted: number;
}

export function fetchDashboardOverview(): Promise<DashboardOverview> {
  return apiRequest<DashboardOverview>("/api/v1/dashboard/overview");
}
