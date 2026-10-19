package com.geolab.client;

import com.geolab.GeoLab;
import com.geolab.worldgen.ScientificFreshWorldPreparation.Prepared;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Planning checkpoints stop cancelled work before any live world data is stamped. */
public final class ScientificWorldPreparationScreen extends Screen {
    private static final ExecutorService PLANNER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "GeoLab terrain planning");
        thread.setDaemon(true);
        return thread;
    });
    private final Screen parent;
    private final Consumer<Prepared> accepted;
    private final CompletableFuture<Prepared> future;
    private final long started = System.nanoTime();
    private volatile boolean cancelled;
    private boolean finished;

    public ScientificWorldPreparationScreen(Screen parent, Supplier<Prepared> work, Consumer<Prepared> accepted) {
        super(Component.translatable("geolab.creation.planning"));
        this.parent = parent;
        this.accepted = accepted;
        this.future = CompletableFuture.supplyAsync(() -> {
            if (cancelled) throw new java.util.concurrent.CancellationException();
            return com.geolab.worldgen.performance.PlanningCancellation.run(() -> cancelled,work);
        }, PLANNER);
    }

    @Override protected void init() {
        int width = Math.min(240, this.width - 32);
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds((this.width - width) / 2, this.height - 32, width, 20).build());
    }

    @Override public void tick() {
        if (finished || cancelled || !future.isDone()) return;
        finished = true;
        if (this.minecraft.gui.screen() != this) return;
        try {
            accepted.accept(future.join());
        } catch (RuntimeException failure) {
            showFailure(this.minecraft, parent, failure);
        }
    }

    public static void showFailure(Minecraft minecraft, Screen parent, Throwable failure) {
        GeoLab.LOGGER.error("Scientific fresh-world preparation failed before world creation", failure);
        Throwable cause = failure;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        String reason = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
        minecraft.setScreenAndShow(new AlertScreen(() -> minecraft.setScreenAndShow(parent),
                Component.translatable("geolab.creation.failed"), Component.literal(reason)));
    }

    @Override public void onClose() {
        cancelled = true;
        future.cancel(false);
        this.minecraft.setScreenAndShow(parent);
    }
    @Override public void removed() {
        if (!finished) {
            cancelled = true;
            future.cancel(false);
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractMenuBackground(graphics);
        int width = Math.min(240, this.width - 32);
        int left = (this.width - width) / 2;
        int y = this.height / 2;
        long milliseconds = (System.nanoTime() - started) / 1_000_000;
        graphics.centeredText(this.font, this.title, this.width / 2, y - 28, 0xFFFFFFFF);
        graphics.fill(left, y, left + width, y + 4, 0xFF33383B);
        int offset = (int) ((milliseconds / 15) % (width - 32));
        graphics.fill(left + offset, y, left + offset + 32, y + 4, 0xFF74C7B6);
        graphics.centeredText(this.font, Component.translatable("geolab.creation.elapsed", milliseconds / 1000),
                this.width / 2, y + 16, 0xFFB0BEC0);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
