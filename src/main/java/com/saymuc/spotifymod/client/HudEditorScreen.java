package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The HUD gets a cursor only in this non-pausing positioning screen. */
final class HudEditorScreen extends Screen {
    private final Screen parent;
    HudEditorScreen(Screen parent) {
        super(Component.literal("Posicionar miniplayer"));
        this.parent = parent;
    }

    @Override protected void init() {
        int w = Math.min(180, width - 16);
        addRenderableWidget(Button.builder(Component.literal("Restaurar posição"), b ->
                SpotifyModClient.preferences().update(p -> p.withPosition(true, PlayerPreferences.DEFAULT.hudPosition())))
                .bounds((width - w) / 2, height - 26, w, 20).build());
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.drawCenteredString(font, "Arraste pela alça superior • Esc para sair", width / 2, 8, 0xFFFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
