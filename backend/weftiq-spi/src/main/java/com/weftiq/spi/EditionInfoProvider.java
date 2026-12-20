package com.weftiq.spi;

/**
 * 版本信息提供器扩展点，企业版模块可覆盖社区版默认实现。
 */
public interface EditionInfoProvider {

    EditionInfo getEditionInfo();
}
