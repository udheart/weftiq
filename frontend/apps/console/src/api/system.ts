export interface EditionInfo {
  edition: string;
  displayName: string;
  version: string;
  features: string[];
}

export interface SystemInfo {
  edition: EditionInfo;
  channels: string[];
  aiProviders: string[];
  extensions: string[];
}

export async function fetchSystemInfo(): Promise<SystemInfo> {
  const response = await fetch("/api/v1/system/info");
  if (!response.ok) {
    throw new Error(`Failed to fetch system info: ${response.status}`);
  }
  return response.json() as Promise<SystemInfo>;
}
