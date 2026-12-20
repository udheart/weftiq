package com.weftiq.spi.message;

public record TextPayload(String text) implements MessagePayload {
}
