package com.weftiq.spi.im;

/**
 * 实时通道推送事件封装（用于 WebSocket 或集群消息总线传输）。
 */
public record RealtimeEvent(
        String type,
        Object data
) {
}
