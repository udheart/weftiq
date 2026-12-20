package com.weftiq.spi.message;

/**
 * 标准化全渠道消息体的强类型载荷接口。
 */
public sealed interface MessagePayload
        permits TextPayload, ImagePayload, FilePayload, VideoPayload, CardPayload, EventPayload {
}
