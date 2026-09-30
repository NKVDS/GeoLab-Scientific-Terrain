package com.geolab.worldgen.height;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelHeightAccessor;

/** Tests section address compatibility without loading or mutating any save. */
public final class TallWorldSectionNbtTest {
    private static int assertions;

    public static void main(String[] args) {
        LevelHeightAccessor tall = LevelHeightAccessor.create(-2048, 8192);
        LevelHeightAccessor vanilla = LevelHeightAccessor.create(-64, 384);
        check(TallWorldSectionNbt.isCandidate(tall), "8192 candidate");
        check(!TallWorldSectionNbt.isCandidate(vanilla), "ordinary remains vanilla");
        for (int y : new int[] {-129, -128, 0, 127, 128, 255, 383, 384}) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Y", y);
            check(TallWorldSectionNbt.readY(tall, tag, (byte) y) == y, "int Y " + y);
            check(TallWorldSectionNbt.readY(vanilla, tag, (byte) y) == (byte) y,
                    "vanilla Y unchanged " + y);
        }
        CompoundTag byteTag = new CompoundTag();
        byteTag.putByte("Y", (byte) -128);
        check(TallWorldSectionNbt.readY(tall, byteTag, -128) == -128, "legacy byte");
        for (int y : new int[] {-130, 385}) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Y", y);
            try {
                TallWorldSectionNbt.readY(tall, tag, (byte) y);
                throw new AssertionError("accepted out-of-light-halo section " + y);
            } catch (IllegalStateException expected) {
                assertions++;
            }
        }
        System.out.println("TallWorldSectionNbtTest assertions=" + assertions);
    }

    private static void check(boolean passed, String label) {
        assertions++;
        if (!passed) throw new AssertionError(label);
    }
}
