package com.weftiq.spi.message;

/**
 * 渠道适配器执行出站消息投递后的结果对象。
 */
public record DeliveryResult(
        boolean success,
        String externalMsgId,
        String errorCode,
        String failureReason,
        boolean retryable
) {

    public static DeliveryResult ok(String externalMsgId) {
        return new DeliveryResult(true, externalMsgId, null, null, false);
    }

    public static DeliveryResult ok() {
        return ok(null);
    }

    public static DeliveryResult failed(String errorCode, String failureReason, boolean retryable) {
        return new DeliveryResult(false, null, errorCode, failureReason, retryable);
    }
}
