package com.geolab.client;

import com.geolab.client.model.ScientificTerrainSelectionModel;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** All controls are a local draft; only Done hands the draft to the directory. */
final class ScientificTerrainSettingsScreen extends Screen {
    private final Screen parent;
    private final ScientificTerrainSelectionModel draft;
    private final Consumer<ScientificTerrainSelectionModel> accepted;
    private int page;
    private int pageRows = 1;
    private Component status = Component.empty();

    ScientificTerrainSettingsScreen(Screen parent, ScientificTerrainSelectionModel selection,
                                    Consumer<ScientificTerrainSelectionModel> accepted) {
        super(Component.translatable("geolab.terrain_config.settings_title"));
        this.parent = parent;
        this.draft = selection.copy();
        this.accepted = accepted;
    }

    @Override protected void init() {
        int width = contentWidth();
        int left = (this.width - width) / 2;
        int third = (width - 8) / 3;
        for (int revision = 3; revision <= 4; revision++) {
            int selectedRevision = revision;
            addRenderableWidget(Button.builder(Component.translatable(!draft.options().isNatural()
                            && draft.options().revision() == revision ? "geolab.terrain_config.version_active"
                            : "geolab.terrain_config.version", revision), button -> {
                        draft.selectLegacy(selectedRevision);
                        page = 0;
                        rebuildWidgets();
                    }).bounds(left + (revision - 3) * (third + 4), 43, third, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.regional_model"), button -> {
            if (!draft.options().isRegionalAlpine()) draft.selectRegionalAlpine();
            page = 0;
            rebuildWidgets();
        }).bounds(left + 2 * (third + 4), 43, width - 2 * (third + 4), 20).build());
        Checkbox materials = addRenderableWidget(Checkbox.builder(
                        Component.translatable("geolab.terrain_config.materials"), this.font)
                .pos(left, 72).maxWidth(width - Checkbox.getBoxSize(this.font) - 4).selected(draft.options().isRegionalAlpineMaterials())
                .onValueChange((box, value) -> {
                    draft.setRegionalAlpineMaterials(value);
                    rebuildWidgets();
                }).build());
        materials.active = draft.options().isRegionalAlpine();
        materials.setTooltip(Tooltip.create(Component.translatable("geolab.terrain_config.materials_scope")));

        int nativeY = 72 + materials.getHeight() + 6;
        Checkbox nativeFill = addRenderableWidget(Checkbox.builder(
                        Component.translatable("geolab.terrain_config.native_fill"), this.font)
                .pos(left, nativeY).maxWidth(width - Checkbox.getBoxSize(this.font) - 4).selected(draft.nativeFillEnabled())
                .onValueChange((box, value) -> draft.setNativeFill(value)).build());
        nativeFill.active = draft.options().isRegionalAlpine();
        nativeFill.setTooltip(Tooltip.create(Component.translatable("geolab.terrain_config.native_fill_scope")));
        int rowsTop = nativeY + nativeFill.getHeight() + 8;

        int rows = pageRows = pageSize(rowsTop);
        int pages = ScientificTerrainSelectionModel.pageCount(entryCount(), rows);
        page = Math.min(page, pages - 1);
        int row = 0;
        if (draft.options().isNatural()) {
            var entries = java.util.stream.IntStream.range(0, entryCount()).boxed().toList();
            for (int entry : ScientificTerrainSelectionModel.page(entries, page, rows)) {
                if(entry==0) {
                    Checkbox remediation = addRenderableWidget(Checkbox.builder(
                                    Component.translatable("geolab.terrain_config.terrain_remediation"),this.font)
                            .pos(left,rowsTop+row++*24).maxWidth(width-Checkbox.getBoxSize(this.font)-4)
                            .selected(draft.options().isTerrainRemediation()).onValueChange((box,value)->{
                                draft.setTerrainRemediation(value);
                                rebuildWidgets();
                            }).build());
                    remediation.active=draft.options().isRegionalAlpine();
                    remediation.setTooltip(Tooltip.create(Component.translatable("geolab.terrain_config.terrain_remediation_scope")));
                    continue;
                }
                var module=draft.modules().get(entry-1);
                String id = module.id().value();
                int y = rowsTop + row++ * 24;
                Checkbox box = addRenderableWidget(Checkbox.builder(moduleName(id), this.font)
                        .pos(left, y).maxWidth(width - 32).selected(draft.naturalEnabled(id))
                        .onValueChange((changed, value) -> {
                            try {
                                draft.setNaturalEnabled(id, value);
                                status = Component.empty();
                            } catch (IllegalArgumentException invalid) {
                                status = Component.translatable("geolab.terrain_config.definitions_changed");
                                rebuildWidgets();
                            }
                        }).build());
                box.setTooltip(Tooltip.create(Component.literal(id + "\n" + module.genesis())));
                addRenderableWidget(Button.builder(Component.literal("..."), button ->
                                this.minecraft.setScreenAndShow(new NaturalModuleSettingsScreen(this, draft, module, () -> {})))
                        .bounds(left + width - 24, y, 24, 20)
                        .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.module_settings"))).build());
            }
        } else {
            for (var module : ScientificTerrainSelectionModel.page(List.of(ScientificGenerationOptions.Module.values()), page, rows)) {
                Checkbox box = addRenderableWidget(Checkbox.builder(moduleName("geolab:" + module.name().toLowerCase(Locale.ROOT)), this.font)
                        .pos(left, rowsTop + row++ * 24).maxWidth(width).selected(draft.options().enabled(module))
                        .onValueChange((changed, value) -> draft.setLegacyModule(module, value)).build());
                box.active = draft.options().revision() == 4;
            }
        }

        Button previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            page--;
            rebuildWidgets();
        }).bounds(left, this.height - 66, 24, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.previous_page"))).build());
        previous.active = page > 0;
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), button -> {
            page++;
            rebuildWidgets();
        }).bounds(left + width - 24, this.height - 66, 24, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.next_page"))).build());
        next.active = page + 1 < pages;
        int half = (width - 4) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(left, this.height - 28, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.done"), button -> {
            try {
                draft.validatedOptions(NaturalExtensionRegistry.registry());
                accepted.accept(draft);
                onClose();
            } catch (IllegalArgumentException invalid) {
                status = Component.translatable("geolab.terrain_config.definitions_changed");
            }
        }).bounds(left + half + 4, this.height - 28, width - half - 4, 20).build());
    }

    static Component moduleName(String id) {
        for (var module : ScientificGenerationOptions.Module.values()) {
            String name = module.name().toLowerCase(Locale.ROOT);
            if (id.equals("geolab:" + name)) return Component.translatable("geolab.terrain_config.module." + name);
        }
        return Component.literal(id);
    }

    private int contentWidth() { return Math.min(520, this.width - 32); }
    private int pageSize(int rowsTop) { return Math.max(1, (this.height - rowsTop - 76) / 24); }
    private int pageSize() { return pageRows; }
    private int entryCount() { return draft.options().isNatural() ? draft.modules().size()+1 : ScientificGenerationOptions.Module.values().length; }
    @Override public void onClose() { this.minecraft.setScreenAndShow(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractMenuBackground(graphics);
        graphics.centeredText(this.font, this.title, this.width / 2, 16, 0xFFFFFFFF);
        graphics.centeredText(this.font, Component.translatable("geolab.terrain_config.page", page + 1,
                ScientificTerrainSelectionModel.pageCount(entryCount(), pageSize())), this.width / 2, this.height - 60, 0xFFE0E0E0);
        graphics.centeredText(this.font, this.font.plainSubstrByWidth(status.getString(), this.width - 32),
                this.width / 2, this.height - 41, 0xFFFFC060);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
