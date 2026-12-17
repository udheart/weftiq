package com.weftiq.core.system;

import com.weftiq.spi.EditionInfo;
import java.util.List;

public record SystemInfo(
        EditionInfo edition,
        List<String> channels,
        List<String> aiProviders,
        List<String> extensions
) {
}
