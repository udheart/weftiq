import { apiRequest, getAuthToken } from "./client";

export type AdoptionStatus = "adopted" | "edited" | "rejected";

export interface AiStatusInfo {
  enabled: boolean;
  providerId: string | null;
  displayName: string | null;
  chatModel: string | null;
  embeddingModel: string | null;
}

export interface AiInteractionView {
  id: string;
  conversationId: string;
  triggerMessageId: string | null;
  replyMessageId: string | null;
  agentId: string | null;
  mode: string;
  providerId: string;
  modelName: string;
  inputText: string | null;
  outputText: string | null;
  citations: Record<string, unknown>[];
  adoptionStatus: string;
  handoffTriggered: boolean;
  handoffReason: string | null;
  promptTokens: number;
  completionTokens: number;
  latencyMs: number;
  status: string;
  errorMessage: string | null;
  createdAt: string;
}

export function fetchAiStatus(): Promise<AiStatusInfo> {
  return apiRequest<AiStatusInfo>("/api/v1/ai/status");
}

export function listAiInteractions(conversationId: string, limit = 8): Promise<AiInteractionView[]> {
  return apiRequest<AiInteractionView[]>(
    `/api/v1/conversations/${conversationId}/ai/interactions?limit=${limit}`,
  );
}

export function updateAiAdoption(
  interactionId: string,
  payload: { adoptionStatus: AdoptionStatus; replyMessageId?: string },
): Promise<AiInteractionView> {
  return apiRequest<AiInteractionView>(`/api/v1/ai/interactions/${interactionId}/adoption`, {
    method: "PATCH",
    body: JSON.stringify(payload),
  });
}

export interface CopilotStreamCallbacks {
  onDelta: (delta: string) => void;
  onDone: (interaction: AiInteractionView) => void;
  onError: (message: string) => void;
}

/**
 * 通过 fetch + ReadableStream 消费坐席 Copilot SSE 逐字流式推荐回复（支持 Bearer 令牌与中途取消）。
 */
export async function streamCopilotSuggest(
  conversationId: string,
  callbacks: CopilotStreamCallbacks,
  signal?: AbortSignal,
): Promise<void> {
  const token = getAuthToken();
  const headers: Record<string, string> = {
    Accept: "text/event-stream",
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch(`/api/v1/conversations/${conversationId}/ai/suggest/stream`, {
    method: "POST",
    headers,
    signal,
  });

  if (!response.ok) {
    let message = `请求失败 (${response.status})`;
    try {
      const err = (await response.json()) as { message?: string };
      if (err.message) message = err.message;
    } catch {
      // 忽略非 JSON 错误体
    }
    callbacks.onError(message);
    return;
  }

  if (!response.body) {
    callbacks.onError("浏览器不支持流式响应读取");
    return;
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";

  const dispatchEventBlock = (block: string) => {
    const lines = block.split(/\r?\n/);
    let eventName = "message";
    const dataLines: string[] = [];
    for (const line of lines) {
      if (line.startsWith("event:")) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith("data:")) {
        dataLines.push(line.slice(5).trim());
      }
    }
    if (dataLines.length === 0) return;
    const rawData = dataLines.join("\n");
    try {
      const parsed = JSON.parse(rawData) as Record<string, unknown>;
      if (eventName === "delta" && typeof parsed.delta === "string") {
        callbacks.onDelta(parsed.delta);
      } else if (eventName === "done") {
        callbacks.onDone(parsed as unknown as AiInteractionView);
      } else if (eventName === "error") {
        callbacks.onError(typeof parsed.message === "string" ? parsed.message : "AI 推荐生成失败");
      }
    } catch {
      // 忽略无法解析的 SSE 帧
    }
  };

  while (true) {
    const { done, value } = await reader.read();
    if (done) {
      buffer += decoder.decode();
      if (buffer.trim()) {
        dispatchEventBlock(buffer);
      }
      break;
    }
    buffer += decoder.decode(value, { stream: true });
    const parts = buffer.split(/\r?\n\r?\n/);
    buffer = parts.pop() ?? "";
    for (const part of parts) {
      if (part.trim()) {
        dispatchEventBlock(part);
      }
    }
  }
}
