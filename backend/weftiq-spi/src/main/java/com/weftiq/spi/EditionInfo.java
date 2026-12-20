package com.weftiq.spi;

import java.util.List;

/**
 * 当前运行版本的元数据信息（社区版 CE / 企业版 EE）。
 */
public record EditionInfo(
        String edition,
        String displayName,
        String version,
        List<String> features
) {
}
