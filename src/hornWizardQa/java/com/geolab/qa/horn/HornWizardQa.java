package com.geolab.qa.horn;

import com.geolab.client.ClimateTerrainDecisionDraft;
import com.geolab.client.GeoLabClientEvents;
import com.geolab.client.ScientificTerrainPresetScreen;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2WorldNbt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

@Mod("geolab_horn_wizard_qa")
public final class HornWizardQa {
    private final long started=System.nanoTime();
    private int stage;
    private S2WorldNbt.Identity expected;
    private static final String WORLD="HornWizardQA";
    public HornWizardQa() {
        if(!Boolean.getBoolean("geolab.hornWizardQa") || !Path.of("").toAbsolutePath().getParent().endsWith("horn-wizard-qa"))
            throw new IllegalStateException("Requires a fresh isolated wizard client");
        NeoForge.EVENT_BUS.addListener(this::tick);
    }
    private void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(stage<0) return;
        try {
            if(System.nanoTime()-started>180_000_000_000L) throw new AssertionError("timeout stage "+stage+" screen="+mc.gui.screen());
            var screen=mc.gui.screen();
            if(stage==0 && screen instanceof TitleScreen) {
                stage++; CreateWorldScreen.openFresh(mc,mc::stop);
            } else if(stage==1 && screen instanceof CreateWorldScreen create) {
                var state=create.getUiState();
                state.setName(WORLD); state.setSeed("73"); state.setGenerateStructures(false);
                state.setWorldType(state.getNormalPresetList().stream().filter(entry->entry.preset().is(GeoLabClientEvents.S2_SEEDED_ALPINE))
                        .findFirst().orElseThrow());
                var wizard=(ScientificTerrainPresetScreen)state.getPresetEditor().createEditScreen(create,state.getSettings());
                wizard.getDraft().setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.Dc);
                wizard.getDraft().setSpawnLatitudeDeg(45);
                wizard.getDraft().setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f);
                expected=wizard.getDraft().toClimateDraftSpec().resolveIdentity(73,S2SeededAlpineChunkGenerator.MODEL);
                stage++; mc.setScreenAndShow(wizard);
            } else if(stage>=2 && stage<=5 && screen instanceof ScientificTerrainPresetScreen) {
                var b=button(screen,stage==5?"锁定":"下一步"); stage++; b.onPress(new KeyEvent(257,0,0));
            } else if(stage==6 && screen instanceof CreateWorldScreen create) {
                var committed=(S2SeededAlpineChunkGenerator)create.getUiState().getSettings().selectedDimensions().overworld();
                if(!committed.resolveWorldIdentity(73).equals(expected)) throw new AssertionError("committed identity");
                stage++;
                var onCreate=CreateWorldScreen.class.getDeclaredMethod("onCreate"); onCreate.setAccessible(true); onCreate.invoke(create);
            } else if (stage==7 && screen instanceof net.minecraft.client.gui.screens.ConfirmScreen confirm) {
                var title=net.minecraft.network.chat.Component.translatable("selectWorld.warning.experimental.title");
                if (!confirm.getTitle().getString().equals(title.getString()))
                    throw new AssertionError("unexpected confirmation: "+confirm.getTitle().getString());
                stage++;
                button(confirm,net.minecraft.network.chat.CommonComponents.GUI_YES.getString()).onPress(new KeyEvent(257,0,0));
            } else if((stage==7 || stage==8) && mc.player!=null && mc.level!=null && mc.getSingleplayerServer()!=null) {
                var server=mc.getSingleplayerServer();
                var result=server.submit(()->{
                    var g=(S2SeededAlpineChunkGenerator)server.overworld().getChunkSource().getGenerator();
                    var e=g.macroPatchEngine().orElseThrow();
                    if(!e.worldIdentity().equals(expected) || e.horns().isEmpty()) throw new AssertionError("live identity");
                    return e.worldIdentity().toString();
                }).join();
                Files.writeString(Path.of("wizard-result.txt"),"HORN_WIZARD_PLAY_OK\n"+result+"\n",StandardOpenOption.CREATE_NEW);
                stage=-1; mc.stop();
            }
        } catch(Throwable failure) {
            org.slf4j.LoggerFactory.getLogger(HornWizardQa.class).error("HORN_WIZARD_FAILED stage={}",stage,failure);
            stage=-1; mc.stop();
        }
    }
    private static Button button(Screen s,String text) {
        return s.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b->b.active && b.getMessage().getString().contains(text)).findFirst().orElseThrow();
    }
}
