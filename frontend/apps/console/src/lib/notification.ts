/**
 * 新访客消息提示音（Web Audio API 合成，零外部音频资源依赖）与后台桌面通知工具。
 */
const SOUND_STORAGE_KEY = "weftiq_alert_sound_enabled";

let sharedAudioCtx: AudioContext | null = null;

export function isSoundEnabled(): boolean {
  try {
    const raw = localStorage.getItem(SOUND_STORAGE_KEY);
    return raw !== "false";
  } catch {
    return true;
  }
}

export function setSoundEnabled(enabled: boolean): void {
  try {
    localStorage.setItem(SOUND_STORAGE_KEY, enabled ? "true" : "false");
  } catch {
    // 忽略存储限制
  }
}

export function playIncomingMessageTone(): void {
  if (!isSoundEnabled()) return;
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return;
    if (!sharedAudioCtx) {
      sharedAudioCtx = new AudioCtx();
    }
    if (sharedAudioCtx.state === "suspended") {
      void sharedAudioCtx.resume();
    }
    const now = sharedAudioCtx.currentTime;
    const osc = sharedAudioCtx.createOscillator();
    const gain = sharedAudioCtx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(880, now);
    osc.frequency.setValueAtTime(1174.66, now + 0.08);
    gain.gain.setValueAtTime(0.001, now);
    gain.gain.exponentialRampToValueAtTime(0.07, now + 0.02);
    gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.22);
    osc.connect(gain);
    gain.connect(sharedAudioCtx.destination);
    osc.start(now);
    osc.stop(now + 0.24);
  } catch {
    // 浏览器未交互前可能禁止自动发声，静默忽略
  }
}

export function requestDesktopNotificationPermission(): void {
  if (typeof Notification === "undefined") return;
  if (Notification.permission === "default") {
    void Notification.requestPermission().catch(() => {});
  }
}

export function notifyVisitorMessage(previewText: string): void {
  playIncomingMessageTone();
  if (
    typeof Notification === "undefined" ||
    !document.hidden ||
    Notification.permission !== "granted"
  ) {
    return;
  }
  try {
    const notice = new Notification("织脉客服 · 收到新访客消息", {
      body: previewText || "您有一条新的访客咨询消息",
      tag: "weftiq-incoming-message",
    });
    notice.onclick = () => {
      window.focus();
      notice.close();
    };
  } catch {
    // 忽略桌面通知异常
  }
}
