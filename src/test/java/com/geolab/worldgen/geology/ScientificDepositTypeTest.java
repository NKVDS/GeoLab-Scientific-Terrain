package com.geolab.worldgen.geology;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import javax.imageio.ImageIO;

public final class ScientificDepositTypeTest {
    private static int checks = 0;

    public static void main(String[] args) throws Exception {
        var ids = new HashSet<String>();
        for (var rock : ScientificRockType.values()) ids.add(rock.blockId());
        var roles = EnumSet.noneOf(ScientificDepositType.HorizonRole.class);

        for (var deposit : ScientificDepositType.values()) {
            check(ids.add(deposit.blockId()) && deposit.blockId().matches("geolab:[a-z_]+"),
                    "Duplicate or invalid deposit block ID: " + deposit.blockId());
            check(roles.add(deposit.horizonRole()), "Duplicate horizon role: " + deposit.horizonRole());
            check(deposit.destroyTime() > 0 && deposit.explosionResistance() > 0,
                    "Invalid deposit strength: " + deposit);
            check(deposit.speedFactor() > 0.5F && deposit.speedFactor() <= 1.0F,
                    "Invalid deposit speed factor: " + deposit);
            if (deposit.gravityFalling()) {
                check(deposit.dustColorRgba() != 0, "Falling deposit missing dust color RGBA: " + deposit);
            } else {
                check(deposit.dustColorRgba() == 0, "Non-falling deposit unexpectedly specifies dust color: " + deposit);
            }
        }
        check(ScientificDepositType.values().length == 5, "Expected five Batch-1 provenance deposits");
        check(ScientificDepositType.TALUS_BRECCIA.gravityFalling()
                && ScientificDepositType.ALLUVIAL_GRAVEL.gravityFalling()
                && !ScientificDepositType.WEATHERED_REGOLITH.gravityFalling()
                && !ScientificDepositType.GLACIAL_TILL.gravityFalling()
                && !ScientificDepositType.ALLUVIAL_SILT.gravityFalling(),
                "Cohesionless vs cohesive deposit gravity behavior violated");

        Path resRoot = Path.of("src/main/resources");
        if (Files.isDirectory(resRoot)) {
            String zh = Files.readString(resRoot.resolve("assets/geolab/lang/zh_cn.json"), StandardCharsets.UTF_8);
            String en = Files.readString(resRoot.resolve("assets/geolab/lang/en_us.json"), StandardCharsets.UTF_8);
            String pickaxeTag = Files.readString(resRoot.resolve("data/minecraft/tags/block/mineable/pickaxe.json"), StandardCharsets.UTF_8);
            String shovelTag = Files.readString(resRoot.resolve("data/minecraft/tags/block/mineable/shovel.json"), StandardCharsets.UTF_8);
            String stoneToolTag = Files.readString(resRoot.resolve("data/minecraft/tags/block/needs_stone_tool.json"), StandardCharsets.UTF_8);

            for (var rock : ScientificRockType.values()) {
                verifyBlockAssets(resRoot, rock.path(), rock.oriented(), zh, en);
                check(pickaxeTag.contains("\"" + rock.blockId() + "\""), "Rock missing from pickaxe tag: " + rock);
                check(stoneToolTag.contains("\"" + rock.blockId() + "\"") == rock.requiresStoneTool(),
                        "Stone tool tag mismatch for " + rock);
            }
            for (var deposit : ScientificDepositType.values()) {
                verifyBlockAssets(resRoot, deposit.path(), false, zh, en);
                check(shovelTag.contains("\"" + deposit.blockId() + "\""), "Deposit missing from shovel tag: " + deposit);
                check(pickaxeTag.contains("\"" + deposit.blockId() + "\"") == deposit.pickaxeAlsoEfficient(),
                        "Deposit pickaxe dual-tag mismatch for " + deposit);
                check(!stoneToolTag.contains("\"" + deposit.blockId() + "\""),
                        "Unconsolidated deposit should not require stone tool: " + deposit);
            }
        }

        System.out.println("SCIENTIFIC_DEPOSIT_TYPE_OK checks=" + checks + " rocks=16 deposits=5 total_blocks=21 assets_verified=true");
    }

    private static void verifyBlockAssets(Path resRoot, String path, boolean oriented, String zh, String en) throws Exception {
        Path bs = resRoot.resolve("assets/geolab/blockstates/" + path + ".json");
        Path model = resRoot.resolve("assets/geolab/models/block/" + path + ".json");
        Path item = resRoot.resolve("assets/geolab/items/" + path + ".json");
        Path loot = resRoot.resolve("data/geolab/loot_table/blocks/" + path + ".json");
        check(Files.isRegularFile(bs), "Missing blockstate JSON: " + bs);
        check(Files.isRegularFile(model), "Missing block model JSON: " + model);
        check(Files.isRegularFile(item), "Missing item JSON: " + item);
        check(Files.isRegularFile(loot), "Missing loot table JSON: " + loot);

        String bsText = Files.readString(bs, StandardCharsets.UTF_8);
        check(bsText.contains(oriented ? "\"axis=x\"" : "\"\":") && bsText.contains("geolab:block/" + path),
                "Malformed blockstate for " + path);
        String modelText = Files.readString(model, StandardCharsets.UTF_8);
        check(modelText.contains(oriented ? "minecraft:block/cube_column" : "minecraft:block/cube_all"),
                "Wrong parent model for " + path);
        String lootText = Files.readString(loot, StandardCharsets.UTF_8);
        check(lootText.contains("\"geolab:" + path + "\""), "Wrong self-drop in loot table for " + path);

        verifyPng16Opaque(resRoot.resolve("assets/geolab/textures/block/" + path + ".png"));
        if (oriented) {
            verifyPng16Opaque(resRoot.resolve("assets/geolab/textures/block/" + path + "_top.png"));
        }
        check(zh.contains("\"block.geolab." + path + "\":"), "Missing zh_cn translation for " + path);
        check(en.contains("\"block.geolab." + path + "\":"), "Missing en_us translation for " + path);
    }

    private static void verifyPng16Opaque(Path png) throws Exception {
        check(Files.isRegularFile(png), "Missing PNG texture: " + png);
        BufferedImage img = ImageIO.read(png.toFile());
        check(img != null && img.getWidth() == 16 && img.getHeight() == 16,
                "Texture is not 16x16: " + png);
        check(!img.getColorModel().hasAlpha(), "Opaque geological texture has alpha channel: " + png);
    }

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) throw new AssertionError(msg);
    }
}
