package com.weftiq.spi.message;

import java.util.Map;

public record CardPayload(
        String cardType,
        String title,
        String subtitle,
        String coverUrl,
        String linkUrl,
        Map<String, Object> extra
) implements MessagePayload {
}
