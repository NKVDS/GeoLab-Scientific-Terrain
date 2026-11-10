package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Bounded export of the actual v15/v17 column samplers, not a separate terrain renderer. */
public final class S2AlpinePreview {
    public static void main(String[] args) throws Exception {
        if (args.length != 5 && args.length != 6) throw new IllegalArgumentException("seed minX minZ side output.csv");
        long seed = Long.parseLong(args[0]);
        int minX = Integer.parseInt(args[1]), minZ = Integer.parseInt(args[2]), side = Integer.parseInt(args[3]);
        if (side < 1 || side > 64 || Math.abs((long) minX) > 29_999_900
                || Math.abs((long) minZ) > 29_999_900) throw new IllegalArgumentException("Unsupported preview bounds");
        var relief = new S2InheritedRelief(seed);
        var materials = new S2InheritedRockMass(seed);
        var talus = new S2TalusRedistribution(new S2DrySlabHistory(relief,
                new S2RunoffHistory(new S2RockfallHistory(relief)), materials));
        var ground = new S2MaterialAwareRunoffHistory(talus, relief, materials);
        boolean coupledMode = args.length == 6 && args[5].equals("coupled");
        var referenceRunout = new S2PostRunoffRunoutHistory(ground::sampleSupport);
        var snow = coupledMode ? new S2AlpineSnowHistory(seed, referenceRunout::sampleSupport)
                : new S2AlpineSnowHistory(seed, ground::sampleSupport);
        boolean runoutMode = args.length == 6 && (args[5].equals("runout") || coupledMode);
        var failure = new S2PostRunoffSlabHistory(talus, relief, materials);
        var runout = coupledMode ? new S2PostRunoffRunoutHistory(failure::sampleSupport)
                : new S2PostRunoffRunoutHistory(ground::sampleSupport);
        var modernSnow = runoutMode ? new S2AlpineSnowHistory(seed, runout::sampleSupport) : snow;
        var settled = new S2MetreSnowRedistribution(modernSnow::sample);
        var referenceFinalSnow = coupledMode ? new S2MetreSnowRedistribution(snow::sample) : null;
        var csv = new StringBuilder("x,z,rock_y,before_rock_y,cover_m,ground_top,before_ground_top,before_eighths,after_eighths,original_water_m3,incoming_water_m3,outgoing_water_m3,final_water_m3,quantization_loss_m3\n");
        double initial = 0, incoming = 0, outgoing = 0, end = 0, discarded = 0;
        int changed = 0, groundChanged = 0;
        for (int z = minZ; z < minZ + side; z++) for (int x = minX; x < minX + side; x++) {
            var cell = settled.cell(x, z, () -> Thread.currentThread().isInterrupted());
            var old = coupledMode ? referenceFinalSnow.sample(x,z) : snow.sample(x, z); var column = cell.column();
            if (!coupledMode && Double.doubleToLongBits(old.terrain().bedrockY()) != Double.doubleToLongBits(column.terrain().bedrockY()))
                throw new AssertionError("Bedrock changed during cover reworking");
            if (coupledMode && column.terrain().bedrockY() > old.terrain().bedrockY() + 1e-12)
                throw new AssertionError("Failure raises bedrock");
            if (!runoutMode && !old.terrain().equals(column.terrain())) throw new AssertionError("Ground changed");
            if (old.terrain().surfaceTop() != column.terrain().surfaceTop()) groundChanged++;
            var checked = S2AlpineColumnCheck.check(column, -64, 384);
            int units = checked.snowBlocks() * 8 + checked.snowLayers();
            if (units != old.snowEighths()) changed++;
            initial += cell.originalSnowWater(); incoming += cell.incomingSnowWater();
            outgoing += cell.outgoingSnowWater(); end += cell.finalSnowWater();
            discarded += checked.unrepresentedSnowWaterMetres();
            csv.append(String.format(Locale.ROOT,"%d,%d,%.17g,%.17g,%.17g,%d,%d,%d,%d,%.17g,%.17g,%.17g,%.17g,%.17g%n",
                    x,z,column.terrain().bedrockY(),old.terrain().bedrockY(),column.terrain().coverMetres(),checked.groundTop(),
                    old.terrain().surfaceTop(),old.snowEighths(),units,cell.originalSnowWater(),cell.incomingSnowWater(),
                    cell.outgoingSnowWater(),cell.finalSnowWater(),checked.unrepresentedSnowWaterMetres()));
        }
        double residual = initial + incoming - outgoing - end;
        if (Math.abs(residual) > 1e-10 * Math.max(1, initial + incoming)) throw new AssertionError("Window water budget failed");
        // Write only after all columns and the owned-window balance have passed.
        Files.writeString(Path.of(args[4]), csv);
        System.out.printf(Locale.ROOT,"seed=%d columns=%d changed=%d changed_ground=%d water_residual_m3=%.12g quantization_loss_m3=%.12g minecraft_tested=false%n",
                seed,side*side,changed,groundChanged,residual,discarded);
    }
}
