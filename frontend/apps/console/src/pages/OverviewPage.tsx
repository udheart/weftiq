import { useQuery } from "@tanstack/react-query";
import {
  Bot,
  CheckCircle2,
  Clock,
  MessageSquare,
  Plug,
  RefreshCw,
  Sparkles,
  Users,
} from "lucide-react";
import { Link } from "react-router-dom";
import { fetchDashboardOverview } from "../api/dashboard";

/**
 * 工作台今日基础运营概览页面。
 */
export function OverviewPage() {
  const { data, isLoading, isFetching, refetch } = useQuery({
    queryKey: ["dashboard-overview"],
    queryFn: fetchDashboardOverview,
    refetchInterval: 20_000,
  });

  const aiAdoptionRate =
    data && data.todayAiInteractions > 0
      ? Math.round((data.todayAiAdopted / data.todayAiInteractions) * 100)
      : 0;

  return (
    <div className="mx-auto max-w-5xl space-y-6 p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-lg font-semibold text-slate-900">今日运营概览</h1>
          <p className="mt-0.5 text-xs text-slate-500">
            实时汇总今日会话量、排队状态、在线坐席与 AI 协同采纳情况（每 20 秒自动刷新）。
          </p>
        </div>
        <button
          type="button"
          onClick={() => void refetch()}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${isFetching ? "animate-spin" : ""}`} />
          立即刷新
        </button>
      </div>

      {isLoading || !data ? (
        <div className="rounded-xl border border-slate-200 bg-white p-8 text-center text-xs text-slate-400">
          正在加载概览统计...
        </div>
      ) : (
        <>
          {/* 核心实时指标卡 */}
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <div className="rounded-xl border border-slate-200 bg-white p-5">
              <div className="flex items-center justify-between text-xs text-slate-500">
                <span>今日新增会话</span>
                <MessageSquare className="h-4 w-4 text-slate-400" />
              </div>
              <div className="mt-3 text-2xl font-semibold text-slate-900">{data.todayConversations}</div>
              <div className="mt-1 text-xs text-slate-400">今日消息总数：{data.todayMessages}</div>
            </div>

            <div className="rounded-xl border border-slate-200 bg-white p-5">
              <div className="flex items-center justify-between text-xs text-slate-500">
                <span>当前排队等待</span>
                <Clock className="h-4 w-4 text-amber-500" />
              </div>
              <div className="mt-3 text-2xl font-semibold text-amber-600">{data.queuedConversations}</div>
              <div className="mt-1 text-xs text-slate-400">
                人工接待中：{data.openConversations} · AI 接待中：{data.botConversations}
              </div>
            </div>

            <div className="rounded-xl border border-slate-200 bg-white p-5">
              <div className="flex items-center justify-between text-xs text-slate-500">
                <span>今日已解决</span>
                <CheckCircle2 className="h-4 w-4 text-emerald-500" />
              </div>
              <div className="mt-3 text-2xl font-semibold text-emerald-600">{data.todayResolved}</div>
              <div className="mt-1 text-xs text-slate-400">已启用接入渠道：{data.enabledChannels} 个</div>
            </div>

            <div className="rounded-xl border border-slate-200 bg-white p-5">
              <div className="flex items-center justify-between text-xs text-slate-500">
                <span>在线坐席</span>
                <Users className="h-4 w-4 text-sky-500" />
              </div>
              <div className="mt-3 text-2xl font-semibold text-slate-900">
                {data.onlineAgents}
                <span className="ml-1 text-sm font-normal text-slate-400">/ {data.totalAgents}</span>
              </div>
              <div className="mt-1 text-xs text-slate-400">忙碌状态：{data.busyAgents} 人</div>
            </div>
          </div>

          {/* AI 协同与快捷入口 */}
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            <section className="rounded-xl border border-slate-200 bg-white p-5">
              <div className="flex items-center justify-between">
                <h2 className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                  <Sparkles className="h-4 w-4 text-indigo-600" />
                  今日 AI 人机协同
                </h2>
                <span className="rounded-full bg-indigo-50 px-2.5 py-0.5 text-xs font-medium text-indigo-700">
                  有效率 {aiAdoptionRate}%
                </span>
              </div>
              <div className="mt-4 grid grid-cols-3 gap-3 text-center">
                <div className="rounded-lg bg-slate-50 p-3">
                  <div className="text-lg font-semibold text-slate-900">{data.todayAiInteractions}</div>
                  <div className="mt-0.5 text-[11px] text-slate-500">AI 推理成功</div>
                </div>
                <div className="rounded-lg bg-slate-50 p-3">
                  <div className="text-lg font-semibold text-indigo-600">{data.todayAiAdopted}</div>
                  <div className="mt-0.5 text-[11px] text-slate-500">采纳 / 自动发送</div>
                </div>
                <div className="rounded-lg bg-slate-50 p-3">
                  <div className="text-lg font-semibold text-sky-600">{data.botConversations}</div>
                  <div className="mt-0.5 text-[11px] text-slate-500">当前 AI 接待中</div>
                </div>
              </div>
            </section>

            <section className="rounded-xl border border-slate-200 bg-white p-5">
              <h2 className="text-sm font-semibold text-slate-900">常用工作入口</h2>
              <div className="mt-4 grid grid-cols-2 gap-3 text-xs">
                <Link
                  to="/inbox"
                  className="flex items-center gap-2 rounded-lg border border-slate-200 p-3 font-medium text-slate-700 hover:bg-slate-50"
                >
                  <MessageSquare className="h-4 w-4 text-slate-500" />
                  进入会话工作台
                </Link>
                <Link
                  to="/quick-replies"
                  className="flex items-center gap-2 rounded-lg border border-slate-200 p-3 font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Bot className="h-4 w-4 text-slate-500" />
                  维护快捷回复话术
                </Link>
                <Link
                  to="/channels"
                  className="flex items-center gap-2 rounded-lg border border-slate-200 p-3 font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Plug className="h-4 w-4 text-slate-500" />
                  管理全渠道接入
                </Link>
                <Link
                  to="/agents"
                  className="flex items-center gap-2 rounded-lg border border-slate-200 p-3 font-medium text-slate-700 hover:bg-slate-50"
                >
                  <Users className="h-4 w-4 text-slate-500" />
                  管理坐席账号
                </Link>
              </div>
            </section>
          </div>
        </>
      )}
    </div>
  );
}
