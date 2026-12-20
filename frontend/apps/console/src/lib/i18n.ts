import i18n from "i18next";
import { initReactI18next } from "react-i18next";

const resources = {
  "zh-CN": {
    translation: {
      brand: "织脉 · Weftiq",
      subtitle: "全渠道即时通讯与人机协同坐席工作台",
      nav: {
        overview: "今日概览",
        inbox: "会话工作台",
        quickReplies: "快捷回复",
        channels: "渠道接入",
        agents: "坐席管理",
      },
      status: {
        online: "在线接待",
        busy: "忙碌",
        offline: "离线",
      },
      role: {
        admin: "管理员",
        agent: "坐席",
      },
      auth: {
        logout: "退出",
      },
      ws: {
        connected: "实时通道已连接",
        connecting: "实时通道连接中...",
        disconnected: "实时通道未连接",
      },
      system: {
        connected: "后端已连接",
        disconnected: "等待后端服务 (localhost:8080)",
        extensions: "已加载扩展",
      },
    },
  },
  "en-US": {
    translation: {
      brand: "Weftiq",
      subtitle: "Omnichannel IM & AI-Human Support Console",
      nav: {
        overview: "Overview",
        inbox: "Inbox",
        quickReplies: "Quick Replies",
        channels: "Channels",
        agents: "Agents",
      },
      status: {
        online: "Online",
        busy: "Busy",
        offline: "Offline",
      },
      role: {
        admin: "Admin",
        agent: "Agent",
      },
      auth: {
        logout: "Logout",
      },
      ws: {
        connected: "WS Connected",
        connecting: "WS Connecting...",
        disconnected: "WS Disconnected",
      },
      system: {
        connected: "Backend Connected",
        disconnected: "Waiting for backend (localhost:8080)",
        extensions: "Loaded Extensions",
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
