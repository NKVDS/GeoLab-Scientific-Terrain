package com.geolab.qa.clienthooks;

import java.nio.file.Path;
import net.neoforged.fml.common.Mod;

@Mod("geolab_client_hooks_qa")
public final class ClientHooksQaMod {
    public ClientHooksQaMod() {
        if (!Boolean.getBoolean("geolab.tallClientClassProbe") || !Path.of("").toAbsolutePath().normalize()
                .getFileName().toString().equals("run-tall-client-class-probe"))
            throw new IllegalStateException("Client hook QA must never run in a player instance");
    }
}
