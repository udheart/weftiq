package com.weftiq.spi;

/**
 * Provides edition metadata. Enterprise modules may override the default CE bean.
 */
public interface EditionInfoProvider {

    EditionInfo getEditionInfo();
}
