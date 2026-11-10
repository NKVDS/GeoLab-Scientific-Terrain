package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Bounded export of the actual v15/v17 column samplers, not a separate terrain renderer. */
public final class S2AlpinePreview {
    public static void main(String[] args) throws Exception {
        if (args.length != 5) throw new IllegalArgumentException("seed minX minZ side output.csv");
        long seed = Long.parseLong(args[0]);
        int minX = Integer.parseInt(args[1]), minZ = Integer.parseInt(args[2]), side = Integer.parseInt(args[3]);
        if (side < 1 || side > 64 || Math.abs((long) minX) > 29_999_900
                || Math.abs((long) minZ) > 29_999_900) throw new IllegalArgumentException("Unsupported preview bounds");
        var relief = new S2InheritedRelief(seed);
        var materials = new S2InheritedRockMass(seed);
        var talus = new S2TalusRedistribution(new S2DrySlabHistory(relief,
                new S2RunoffHistory(new S2RockfallHistory(relief)), materials));
        var ground = new S2MaterialAwareRunoffHistory(talus, relief, materials);
        var snow = new S2AlpineSnowHistory(seed, ground::sampleSupport);
        var settled = new S2MetreSnowRedistribution(snow::sample);
        var csv = new StringBuilder("x,z,rock_y,cover_m,ground_top,before_eighths,after_eighths,original_water_m3,incoming_water_m3,outgoing_water_m3,final_water_m3,quantization_loss_m3\n");
        double initial = 0, incoming = 0, outgoing = 0, end = 0, discarded = 0;
        int changed = 0;
        for (int z = minZ; z < minZ + side; z++) for (int x = minX; x < minX + side; x++) {
            var cell = settled.cell(x, z, () -> Thread.currentThread().isInterrupted());
            var old = snow.sample(x, z); var column = cell.column();
            if (!old.terrain().equals(column.terrain())) throw new AssertionError("Ground changed");
            var checked = S2AlpineColumnCheck.check(column, -64, 384);
            int units = checked.snowBlocks() * 8 + checked.snowLayers();
            if (units != old.snowEighths()) changed++;
            initial += cell.originalSnowWater(); incoming += cell.incomingSnowWater();
            outgoing += cell.outgoingSnowWater(); end += cell.finalSnowWater();
            discarded += checked.unrepresentedSnowWaterMetres();
            csv.append(String.format(Locale.ROOT,"%d,%d,%.17g,%.17g,%d,%d,%d,%.17g,%.17g,%.17g,%.17g,%.17g%n",
                    x,z,column.terrain().bedrockY(),column.terrain().coverMetres(),checked.groundTop(),
                    old.snowEighths(),units,cell.originalSnowWater(),cell.incomingSnowWater(),
                    cell.outgoingSnowWater(),cell.finalSnowWater(),checked.unrepresentedSnowWaterMetres()));
        }
        double residual = initial + incoming - outgoing - end;
        if (Math.abs(residual) > 1e-10 * Math.max(1, initial + incoming)) throw new AssertionError("Window water budget failed");
        // Write only after all columns and the owned-window balance have passed.
        Files.writeString(Path.of(args[4]), csv);
        System.out.printf(Locale.ROOT,"seed=%d columns=%d changed=%d water_residual_m3=%.12g quantization_loss_m3=%.12g minecraft_tested=false%n",
                seed,side*side,changed,residual,discarded);
    }
}
