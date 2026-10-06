package com.geolab.client.model;
public final class ScientificTerrainDirectoryTest {
    public static void main(String[] args) {
        var directory = new ScientificTerrainDirectory(false);
        require(directory.page() == ScientificTerrainDirectory.Page.CLIMATE && !directory.selected());
        try { directory.selectBareRock(); throw new AssertionError("Skipped climate/mountain"); }
        catch (IllegalStateException expected) { }
        directory.enterCold(); directory.enterAlpine();
        require(!directory.selected());
        directory.selectBareRock(); require(directory.selected());
        require(directory.back() && directory.page() == ScientificTerrainDirectory.Page.MOUNTAIN);
        require(directory.back() && directory.page() == ScientificTerrainDirectory.Page.CLIMATE);
        require(!directory.back() && directory.selected());
        var restored = new ScientificTerrainDirectory(true);
        require(restored.page() == ScientificTerrainDirectory.Page.SURFACE && restored.selected());
        System.out.println("TERRAIN_DIRECTORY_OK ordered_path=true restoration=true");
    }
    private static void require(boolean value) { if (!value) throw new AssertionError(); }
}
