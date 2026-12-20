/**
 * 统一后端 REST 请求封装，提取服务端中文业务错误提示。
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

export async function apiRequest<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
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
    throw new ApiRequestError(response.status, code, message);
  }

  return (await response.json()) as T;
}
