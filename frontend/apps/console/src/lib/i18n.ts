import i18n from "i18next";
import { initReactI18next } from "react-i18next";

const resources = {
  "zh-CN": {
    translation: {
      brand: "织脉 · Weftiq",
      subtitle: "全渠道即时通讯与人机协同坐席工作台",
      nav: {
        inbox: "会话工作台",
        channels: "渠道接入",
      },
      status: {
        online: "在线接待",
        busy: "忙碌",
        offline: "离线",
      },
      system: {
        connected: "后端已连接",
        disconnected: "等待后端服务 (localhost:8080)",
        channels: "已启用渠道",
        extensions: "已加载扩展",
      },
      inbox: {
        title: "实时会话队列",
        empty: "当前暂无访客会话，等待接入 WebSocket / 全渠道消息。",
        copilotTitle: "AI 协同与扩展插槽",
        copilotEmpty: "社区版默认插槽已就绪，可通过 @weftiq/plugin-api 注册 AI 辅助或企业版面板。",
      },
      channels: {
        title: "全渠道连接器",
        description: "社区版内置 Web Widget 渠道，其他渠道通过 weftiq-spi 扩展注册。",
      },
    },
  },
  "en-US": {
    translation: {
      brand: "Weftiq",
      subtitle: "Omnichannel IM & AI-Human Support Console",
      nav: {
        inbox: "Inbox",
        channels: "Channels",
      },
      status: {
        online: "Online",
        busy: "Busy",
        offline: "Offline",
      },
      system: {
        connected: "Backend Connected",
        disconnected: "Waiting for backend (localhost:8080)",
        channels: "Active Channels",
        extensions: "Loaded Extensions",
      },
      inbox: {
        title: "Live Conversations",
        empty: "No active conversations yet. Ready for WebSocket and omnichannel events.",
        copilotTitle: "AI Copilot & Extension Slots",
        copilotEmpty: "CE sidebar slot ready. Register AI copilot or EE panels via @weftiq/plugin-api.",
      },
      channels: {
        title: "Omnichannel Adapters",
        description: "Web Widget ships with CE. Additional channels register via weftiq-spi.",
      },
    },
  },
};

void i18n.use(initReactI18next).init({
  resources,
  lng: "zh-CN",
  fallbackLng: "en-US",
  interpolation: {
    escapeValue: false,
  },
});

export default i18n;
