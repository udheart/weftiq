package com.weftiq.spi;

/**
 * Marker SPI for pluggable extensions registered by community plugins or weftiq-ee.
 */
public interface WeftiqExtension {

    String getId();

    String getName();

    String getDescription();
}
