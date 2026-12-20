/**
 * 统一后端 REST 请求封装：自动注入 Bearer 令牌、提取中文业务错误并在登录失效时回调清理会话。
 */
export interface ApiErrorBody {
  code?: string;
  message?: string;
}

export class ApiRequestError extends Error {
  code: string;
  status: number;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

const AUTH_TOKEN_STORAGE_KEY = "weftiq_auth_token";
let unauthorizedListener: ((reason?: string) => void) | null = null;

export function getAuthToken(): string | null {
  try {
    return localStorage.getItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function setAuthToken(token: string | null): void {
  try {
    if (token) {
      localStorage.setItem(AUTH_TOKEN_STORAGE_KEY, token);
    } else {
      localStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
    }
  } catch {
    // 忽略无痕模式存储异常
  }
}

export function setUnauthorizedListener(listener: ((reason?: string) => void) | null): void {
  unauthorizedListener = listener;
}

export interface ApiRequestOptions extends RequestInit {
  skipAuth?: boolean;
}

export async function apiRequest<T>(path: string, init?: ApiRequestOptions): Promise<T> {
  const { skipAuth = false, headers: customHeaders, ...rest } = init ?? {};
  const token = skipAuth ? null : getAuthToken();

  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(customHeaders as Record<string, string> | undefined),
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch(path, {
    ...rest,
    headers,
  });

  if (!response.ok) {
    let code = "HTTP_ERROR";
    let message = `请求失败 (${response.status})`;
    try {
      const body = (await response.json()) as ApiErrorBody;
      if (body.code) code = body.code;
      if (body.message) message = body.message;
    } catch {
      // 响应非 JSON 时保留默认文案
    }

    const isAuthEndpoint =
      path.startsWith("/api/v1/auth/login") || path.startsWith("/api/v1/auth/setup");
    if (!isAuthEndpoint && (response.status === 401 || code === "AGENT_DISABLED")) {
      setAuthToken(null);
      unauthorizedListener?.(message);
    }

    throw new ApiRequestError(response.status, code, message);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }
  return JSON.parse(text) as T;
}
