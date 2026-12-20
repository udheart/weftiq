package com.weftiq.spi;

/**
 * 可插拔扩展模块标记接口，供社区插件或企业版模块注册使用。
 */
public interface WeftiqExtension {

    String getId();

    String getName();

    String getDescription();
}
