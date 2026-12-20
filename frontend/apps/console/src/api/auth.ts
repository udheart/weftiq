import type { AgentView } from "./agents";
import { apiRequest } from "./client";

export interface AuthStatusView {
  initialized: boolean;
}

export interface AuthSessionView {
  token: string;
  expiresAt: string;
  agent: AgentView;
}

export interface SetupAdminPayload {
  username: string;
  email?: string;
  password: string;
  displayName: string;
}

export interface LoginPayload {
  username: string;
  password: string;
}

export function fetchAuthStatus(): Promise<AuthStatusView> {
  return apiRequest<AuthStatusView>("/api/v1/auth/status", { skipAuth: true });
}

export function setupInitialAdmin(payload: SetupAdminPayload): Promise<AuthSessionView> {
  return apiRequest<AuthSessionView>("/api/v1/auth/setup", {
    method: "POST",
    body: JSON.stringify(payload),
    skipAuth: true,
  });
}

export function loginWithPassword(payload: LoginPayload): Promise<AuthSessionView> {
  return apiRequest<AuthSessionView>("/api/v1/auth/login", {
    method: "POST",
    body: JSON.stringify(payload),
    skipAuth: true,
  });
}

export function fetchCurrentAgent(): Promise<AgentView> {
  return apiRequest<AgentView>("/api/v1/auth/me");
}

export function logoutCurrentAgent(): Promise<void> {
  return apiRequest<void>("/api/v1/auth/logout", {
    method: "POST",
  });
}

export function changeOwnPassword(payload: {
  currentPassword: string;
  newPassword: string;
}): Promise<void> {
  return apiRequest<void>("/api/v1/auth/change-password", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}
