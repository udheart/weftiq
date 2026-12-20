import { mountWeftiqWidget } from "./index";

const params = new URLSearchParams(window.location.search);
const initialChannelKey = params.get("channelKey") || "demo_web";
const initialVisitorName = params.get("visitorName") || "";

const channelInput = document.getElementById("channel-input") as HTMLInputElement | null;
const nameInput = document.getElementById("name-input") as HTMLInputElement | null;
const applyBtn = document.getElementById("apply-btn");
const newVisitorBtn = document.getElementById("new-visitor-btn");

if (channelInput) channelInput.value = initialChannelKey;
if (nameInput) nameInput.value = initialVisitorName;

function mountFromInputs(forceNewVisitor = false) {
  const channelKey = channelInput?.value.trim() || "demo_web";
  const visitorName = nameInput?.value.trim() || undefined;
  const visitorUid = forceNewVisitor
    ? `v_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`
    : undefined;
  if (forceNewVisitor && visitorUid) {
    try {
      localStorage.setItem(`weftiq_visitor_uid_${channelKey}`, visitorUid);
    } catch {
      // 忽略存储限制
    }
  }
  mountWeftiqWidget({
    title: "织脉 · Weftiq 在线客服",
    channelKey,
    visitorUid,
    visitorName,
  });
}

applyBtn?.addEventListener("click", () => mountFromInputs(false));
newVisitorBtn?.addEventListener("click", () => mountFromInputs(true));

mountFromInputs(false);
