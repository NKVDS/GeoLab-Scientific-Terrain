package com.geolab.client.model;

/** The supported theme path; navigating a directory never changes generation settings. */
public final class ScientificTerrainDirectory {
    public enum Page { CLIMATE, MOUNTAIN, SURFACE }
    private Page page;
    private boolean bareRockSelected;

    public ScientificTerrainDirectory(boolean restoredSelection) {
        page = restoredSelection ? Page.SURFACE : Page.CLIMATE;
        bareRockSelected = restoredSelection;
    }
    public Page page() { return page; }
    public boolean selected() { return bareRockSelected; }
    public void enterCold() {
        if (page != Page.CLIMATE) throw new IllegalStateException("Climate directory is not open");
        page = Page.MOUNTAIN;
    }
    public void enterAlpine() {
        if (page != Page.MOUNTAIN) throw new IllegalStateException("Mountain directory is not open");
        page = Page.SURFACE;
    }
    public void selectBareRock() {
        if (page != Page.SURFACE) throw new IllegalStateException("Select climate and mountain first");
        bareRockSelected = true;
    }
    public boolean back() {
        if (page == Page.CLIMATE) return false;
        page = page == Page.SURFACE ? Page.MOUNTAIN : Page.CLIMATE;
        return true;
    }
}
