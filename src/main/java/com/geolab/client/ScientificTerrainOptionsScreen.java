package com.geolab.client;

import com.geolab.client.model.ScientificTerrainSelectionModel;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Separate, cancellable settings draft for the selected regional theme. */
final class ScientificTerrainOptionsScreen extends Screen {
    private final ScientificTerrainPresetScreen parent;
    private final ScientificTerrainSelectionModel draft;
    private int page;
    private Component status = Component.empty();

    ScientificTerrainOptionsScreen(ScientificTerrainPresetScreen parent, ScientificTerrainSelectionModel selection) {
        super(Component.translatable("geolab.terrain_directory.configure"));
        this.parent = parent;
        this.draft = selection.copy();
    }
    private int pageSize() { return Math.max(1, (height - 190) / 26); }
    @Override protected void init() {
        var l = TerrainScreenStyle.layout(width, height);
        addRenderableWidget(new TerrainMenuButton(12, 72, l.sidebarWidth() - 24, 28,
                Component.translatable("geolab.terrain_directory.up"), b -> onClose(), () -> false));
        addRenderableWidget(Checkbox.builder(Component.literal(font.plainSubstrByWidth(Component.translatable("geolab.terrain_options.scientific_geology").getString(), l.contentWidth() - 24)), font)
                .pos(l.contentLeft(), 63).maxWidth(l.contentWidth()).selected(draft.options().isRegionalAlpineMaterials())
                .onValueChange((box, value) -> draft.setScientificMaterials(value)).build());
        int pages = ScientificTerrainSelectionModel.pageCount(draft.modules().size(), pageSize());
        page = Math.min(page, pages - 1);
        int row = 0;
        for (var module : ScientificTerrainSelectionModel.page(draft.modules(), page, pageSize())) {
            String id = module.id().value();
            int y = 103 + row++ * 26;
            String key = "geolab.terrain_config.module." + id.substring(id.indexOf(':') + 1);
            Component label = net.minecraft.locale.Language.getInstance().has(key)
                    ? Component.translatable(key) : Component.literal(id);
            addRenderableWidget(Checkbox.builder(Component.literal(font.plainSubstrByWidth(label.getString(), l.contentWidth() - 84)), font).pos(l.contentLeft(), y).maxWidth(l.contentWidth() - 64)
                    .selected(draft.naturalEnabled(id)).onValueChange((box, value) -> draft.setNaturalEnabled(id, value)).build());
            addRenderableWidget(new TerrainMenuButton(l.contentLeft() + l.contentWidth() - 56, y - 1, 56, 22,
                    Component.translatable("geolab.terrain_options.parameters"), b -> minecraft.setScreenAndShow(
                            new NaturalModuleSettingsScreen(this, draft, module, () -> {})), () -> false));
        }
        addRenderableWidget(new TerrainMenuButton(l.contentLeft(), height - 67, 28, 22, Component.literal("<"),
                b -> { page--; rebuildWidgets(); }, () -> false)).active = page > 0;
        addRenderableWidget(new TerrainMenuButton(l.contentLeft() + l.contentWidth() - 28, height - 67, 28, 22,
                Component.literal(">"), b -> { page++; rebuildWidgets(); }, () -> false)).active = page + 1 < pages;
        addRenderableWidget(new TerrainMenuButton(12, l.footerY(), l.sidebarWidth() - 24, 22,
                Component.translatable("gui.cancel"), b -> onClose(), () -> false));
        addRenderableWidget(new TerrainMenuButton(l.contentLeft(), l.footerY(), l.contentWidth(), 22,
                Component.translatable("geolab.terrain_config.done"), b -> {
                    try {
                        draft.validatedOptions(NaturalExtensionRegistry.registry());
                        parent.adoptOptions(draft);
                        onClose();
                    } catch (IllegalArgumentException invalid) {
                        status = Component.translatable("geolab.terrain_directory.apply_failed", invalid.getMessage());
                    }
                }, () -> false));
    }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        var l = TerrainScreenStyle.layout(width, height);
        TerrainScreenStyle.background(g, font, width, height, Component.translatable("geolab.terrain_directory.bare_rock"));
        g.text(font, title, l.contentLeft(), 22, TerrainScreenStyle.TEXT, false);
        g.text(font, Component.translatable("geolab.terrain_options.description"), l.contentLeft(), 42, TerrainScreenStyle.MUTED, false);
        g.text(font, Component.translatable("geolab.terrain_options.landforms"), l.contentLeft(), 87, TerrainScreenStyle.ACCENT, false);
        g.centeredText(font, Component.translatable("geolab.terrain_config.page", page + 1,
                ScientificTerrainSelectionModel.pageCount(draft.modules().size(), pageSize())),
                l.contentLeft() + l.contentWidth()/2, height - 60, TerrainScreenStyle.MUTED);
        if (!status.getString().isEmpty()) g.text(font, font.plainSubstrByWidth(status.getString(), l.contentWidth()),
                l.contentLeft(), height - 85, 0xFFFFC060);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }
}
