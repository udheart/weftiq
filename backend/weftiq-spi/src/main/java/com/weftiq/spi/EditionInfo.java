package com.weftiq.spi;

import java.util.List;

/**
 * Runtime metadata describing the active Weftiq edition (CE / EE).
 */
public record EditionInfo(
        String edition,
        String displayName,
        String version,
        List<String> features
) {
}
