package com.geolab.client;

import com.geolab.client.model.ScientificTerrainSelectionModel;
import com.geolab.worldgen.ScientificGenerationOptions.ModuleSelection;
import com.geolab.worldgen.extension.ModuleSpec;
import com.geolab.worldgen.extension.ParameterSchema;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Registry-private controls only. Fact-dependent eligibility remains a compiler check. */
final class NaturalModuleSettingsScreen extends Screen {
    private final Screen parent;
    private final ScientificTerrainSelectionModel selection;
    private final ModuleSpec<?> module;
    private final Runnable committed;
    private final Map<String, String> drafts = new TreeMap<>();
    private String variantId;
    private int parameterPage;
    private Component status = Component.empty();
    private Button done;

    NaturalModuleSettingsScreen(Screen parent, ScientificTerrainSelectionModel selection,
                                ModuleSpec<?> module, Runnable committed) {
        super(Component.literal(module.id().value()));
        this.parent = parent;
        this.selection = selection;
        this.module = module;
        this.committed = committed;
        ModuleSelection previous = selection.selection(module.id().value());
        variantId = previous.variantId();
        previous.parameters().forEach((key, value) -> drafts.put(key, Double.toString(value)));
    }

    @Override protected void init() {
        int contentWidth = Math.max(160, Math.min(600, this.width - 32));
        int left = (this.width - contentWidth) / 2;
        Button variant = addRenderableWidget(Button.builder(variantLabel(), button -> {
            var ids = selection.variants(module.id().value()).stream().map(v -> v.id().value()).toList();
            int index = variantId == null ? -1 : ids.indexOf(variantId);
            variantId = index + 1 < ids.size() ? ids.get(index + 1) : null;
            rebuildWidgets();
        }).bounds(left, 46, contentWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.variant"))).build());
        variant.active = !selection.variants(module.id().value()).isEmpty();

        List<String> fields = module.privateParameters().fields().keySet().stream().sorted().toList();
        int pageSize = Math.max(1, (this.height - 94 - 96) / 28);
        int pages = ScientificTerrainSelectionModel.pageCount(fields.size(), pageSize);
        parameterPage = Math.min(parameterPage, pages - 1);
        int row = 0;
        for (String key : ScientificTerrainSelectionModel.page(fields, parameterPage, pageSize)) {
            ParameterSchema.Field field = module.privateParameters().fields().get(key);
            int y = 94 + row++ * 28;
            int inputWidth = Math.min(150, contentWidth / 2);
            EditBox input = new EditBox(this.font, left + contentWidth - inputWidth, y, inputWidth, 20,
                    Component.literal(key));
            input.setMaxLength(64);
            input.setValue(drafts.getOrDefault(key, ""));
            input.setTooltip(Tooltip.create(Component.literal(key + " [" + field.minimum() + ", " + field.maximum()
                    + "] " + field.unit() + "\n" + field.scope() + "\n"
                    + Component.translatable("geolab.terrain_config.parameter_default", inheritedValue(key)).getString())));
            input.setResponder(text -> {
                drafts.put(key, text);
                updateValidity();
            });
            addRenderableWidget(input);
        }

        Button previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            parameterPage--;
            rebuildWidgets();
        }).bounds(left, this.height - 91, 24, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.previous_page"))).build());
        previous.active = parameterPage > 0;
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), button -> {
            parameterPage++;
            rebuildWidgets();
        }).bounds(left + contentWidth - 24, this.height - 91, 24, 20)
                .tooltip(Tooltip.create(Component.translatable("geolab.terrain_config.next_page"))).build());
        next.active = parameterPage + 1 < pages;

        int half = (contentWidth - 4) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(left, this.height - 30, half, 20).build());
        done = addRenderableWidget(Button.builder(Component.translatable("geolab.terrain_config.done"), button -> {
            try {
                selection.setSelection(module.id().value(), readDraft());
                committed.run();
                onClose();
            } catch (IllegalArgumentException invalid) {
                status = Component.translatable("geolab.terrain_config.parameter_invalid");
            }
        }).bounds(left + half + 4, this.height - 30, contentWidth - half - 4, 20).build());
        updateValidity();
    }

    private Component variantLabel() {
        return variantId == null ? Component.translatable("geolab.terrain_config.variant_default")
                : Component.literal(variantId);
    }
    private double inheritedValue(String key) {
        if (variantId != null) {
            for (var variant : selection.variants(module.id().value())) {
                if (variant.id().value().equals(variantId) && variant.conditionedDefaults().containsKey(key))
                    return variant.conditionedDefaults().get(key);
            }
        }
        return module.privateParameters().fields().get(key).defaultValue();
    }
    private ModuleSelection readDraft() {
        var parameters = new TreeMap<String, Double>();
        drafts.forEach((key, text) -> {
            if (text.isBlank()) return;
            double value = Double.parseDouble(text);
            var field = module.privateParameters().fields().get(key);
            if (field == null) throw new IllegalArgumentException("Unknown private control " + key);
            field.validate(value);
            parameters.put(key, value);
        });
        return new ModuleSelection(variantId, parameters);
    }
    private void updateValidity() {
        try {
            readDraft();
            status = Component.empty();
            if (done != null) done.active = true;
        } catch (IllegalArgumentException invalid) {
            status = Component.translatable("geolab.terrain_config.parameter_invalid");
            if (done != null) done.active = false;
        }
    }

    @Override public void onClose() { this.minecraft.setScreenAndShow(parent); }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.extractMenuBackground(graphics);
        graphics.centeredText(this.font, this.font.plainSubstrByWidth(this.title.getString(), this.width - 32),
                this.width / 2, 16, 0xFFFFFFFF);
        int contentWidth = Math.max(160, Math.min(600, this.width - 32));
        int left = (this.width - contentWidth) / 2;
        List<String> fields = module.privateParameters().fields().keySet().stream().sorted().toList();
        int pageSize = Math.max(1, (this.height - 94 - 96) / 28);
        int row = 0;
        for (String key : ScientificTerrainSelectionModel.page(fields, parameterPage, pageSize)) {
            graphics.text(this.font, this.font.plainSubstrByWidth(key, contentWidth / 2 - 10),
                    left, 100 + row++ * 28, 0xFFE0E0E0);
        }
        if (fields.isEmpty()) graphics.centeredText(this.font,
                Component.translatable("geolab.terrain_config.no_private_parameters"), this.width / 2, 94, 0xFFA0A0A0);
        graphics.centeredText(this.font, Component.translatable("geolab.terrain_config.page", parameterPage + 1,
                ScientificTerrainSelectionModel.pageCount(fields.size(), pageSize)), this.width / 2, this.height - 85, 0xFFE0E0E0);
        graphics.textWithWordWrap(this.font, Component.translatable("geolab.terrain_config.natural_warning"),
                left, 71, contentWidth, 0xFFFFC060);
        graphics.centeredText(this.font, this.font.plainSubstrByWidth(status.getString(), this.width - 32),
                this.width / 2, this.height - 48, 0xFFFFC060);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
