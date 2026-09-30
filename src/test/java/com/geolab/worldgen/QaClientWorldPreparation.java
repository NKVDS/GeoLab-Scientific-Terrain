package com.geolab.worldgen;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** Only modifies the explicitly named, copied QA world, never a user's save. */
public final class QaClientWorldPreparation {
    public static void main(String[] args) throws Exception {
        Path root = Path.of("run-packaged-client", "saves", "GeoLab-Seepage-QA").toAbsolutePath().normalize();
        if (!Files.exists(root.resolve(".geolab-qa-copy"))) throw new IllegalStateException("QA copy marker missing");
        Path file = root.resolve("level.dat");
        var tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        var data = tag.getCompoundOrEmpty("Data");
        data.putBoolean("allowCommands", true);
        data.putInt("GameType", 3);
        data.putString("LevelName", "GeoLab Seepage QA");
        tag.put("Data", data);
        NbtIo.writeCompressed(tag, file);
        var check = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("Data");
        if (!check.getBooleanOr("allowCommands", false) || check.getIntOr("GameType", -1) != 3) throw new IllegalStateException("QA settings not saved");
        System.out.println("QA_COPY_READY spectator=true commands=true path=" + root);
    }
}
