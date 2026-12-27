package com.sedmelluq.discord.lavaplayer.natives;

import com.sedmelluq.lava.common.natives.NativeLibraryLoader;

/**
 * Methods for loading the connector library.
 */
public class ConnectorNativeLibLoader {
    private static final NativeLibraryLoader loader =
        NativeLibraryLoader.create(ConnectorNativeLibLoader.class, "connector");

    /**
     * Loads the connector library for the current system
     */
    public static void loadConnectorLibrary() {
        loader.load();
    }
}
