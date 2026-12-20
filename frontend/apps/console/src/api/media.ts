import { ApiRequestError, getAuthToken } from "./client";

export interface StoredMedia {
  objectKey: string;
  url: string;
  fileName: string;
  mimeType: string;
  sizeBytes: number;
  image: boolean;
}

/**
 * 坐席端上传图片或文件附件（使用 multipart/form-data）。
 */
export async function uploadAgentMedia(file: File): Promise<StoredMedia> {
  const token = getAuthToken();
  const formData = new FormData();
  formData.append("file", file);

  const headers: Record<string, string> = {};
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const response = await fetch("/api/v1/media/upload", {
    method: "POST",
    headers,
    body: formData,
  });

  if (!response.ok) {
    let code = "UPLOAD_ERROR";
    let message = `文件上传失败 (${response.status})`;
    try {
      const err = (await response.json()) as { code?: string; message?: string };
      if (err.code) code = err.code;
      if (err.message) message = err.message;
    } catch {
      // 忽略非 JSON 错误体
    }
    throw new ApiRequestError(response.status, code, message);
  }

  return (await response.json()) as StoredMedia;
}
