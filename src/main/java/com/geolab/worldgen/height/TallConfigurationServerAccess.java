package com.geolab.worldgen.height;

import net.minecraft.server.MinecraftServer;

/** Access to the authoritative server behind configuration listeners. */
public interface TallConfigurationServerAccess {
    MinecraftServer geolab$server();
}
