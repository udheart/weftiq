package com.weftiq.spi.message;

import java.util.Map;

public record EventPayload(
        String eventCode,
        Map<String, Object> data
) implements MessagePayload {
}
