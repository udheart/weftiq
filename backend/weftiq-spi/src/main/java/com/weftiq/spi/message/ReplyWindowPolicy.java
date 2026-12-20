package com.weftiq.spi.message;

import java.time.Instant;

/**
 * 外部平台回复窗口限制（如微信、抖音、小红书的 48 小时互动窗口与条数配额）。
 */
public record ReplyWindowPolicy(
        Instant replyDeadlineAt,
        Integer replyQuotaRemaining
) {
}
