package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** A dedicated editor over Minecraft's native KeyMapping objects, including mouse bindings. */
final class SpotifyKeybindScreen extends Screen {
    private static final int PAGE_SIZE = 4;
    private static final SpotifyKeys.Action[] ACTIONS = SpotifyKeys.Action.values();
    private final Screen parent;
    private SpotifyKeys.Action selected;
    private int page;
    private final Button[] keyButtons = new Button[PAGE_SIZE];

    SpotifyKeybindScreen(Screen parent) {
        super(Component.literal("Teclas do Spotify"));
        this.parent = parent;
    }

    @Override protected void init() {
        int w = Math.min(330, width - 12), x = (width - w) / 2;
        int y = Math.max(36, (height - 136) / 2);
        int buttonW = Math.min(110, w / 3);
        for (int i = 0; i < PAGE_SIZE; i++) {
            if (page * PAGE_SIZE + i >= ACTIONS.length) { keyButtons[i] = null; continue; }
            SpotifyKeys.Action action = ACTIONS[page * PAGE_SIZE + i];
            int rowY = y + i * 24;
            keyButtons[i] = addRenderableWidget(Button.builder(Component.empty(), b -> {
                selected = action;
                refresh();
            }).bounds(x + w - buttonW - 46, rowY, buttonW, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
                SpotifyKeys.rebind(minecraft, action, action.mapping.getDefaultKey());
                refresh();
            }).bounds(x + w - 42, rowY, 42, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal(page == (ACTIONS.length - 1) / PAGE_SIZE ? "Primeira página" : "Próxima página"), b -> {
            page = (page + 1) % ((ACTIONS.length + PAGE_SIZE - 1) / PAGE_SIZE); selected = null; rebuildWidgets();
        }).bounds(x, y + 100, (w - 4) / 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Voltar"), b -> onClose())
                .bounds(x + (w + 4) / 2, y + 100, (w - 4) / 2, 20).build());
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < PAGE_SIZE; i++) {
            if (keyButtons[i] == null) continue;
            SpotifyKeys.Action action = ACTIONS[page * PAGE_SIZE + i];
            Component label = selected == action ? Component.literal("> ... <").withStyle(ChatFormatting.YELLOW)
                    : Component.literal(SpotifyKeys.shortLabel(action));
            if (selected != action && SpotifyKeys.conflict(minecraft, action))
                label = label.copy().withStyle(ChatFormatting.RED);
            keyButtons[i].setMessage(label);
        }
    }

    private void assign(InputConstants.Key key) {
        SpotifyKeys.rebind(minecraft, selected, key);
        selected = null;
        refresh();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (selected != null) {
            assign(event.key() == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (selected != null) {
            assign(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xF01A2228);
        g.drawCenteredString(font, title, width / 2, 9, 0xFFF5F7F8);
        g.drawCenteredString(font, selected == null ? "Vermelho = conflito. Também nas opções do Minecraft."
                : "Pressione uma tecla ou botão do mouse (Esc limpa).", width / 2, 22, 0xFFB6C4C8);
        int w = Math.min(330, width - 12), x = (width - w) / 2;
        int y = Math.max(36, (height - 136) / 2);
        int maxLabel = w - Math.min(110, w / 3) - 50;
        for (int i = 0; i < PAGE_SIZE; i++) {
            if (page * PAGE_SIZE + i >= ACTIONS.length) break;
            String label = Component.translatable(ACTIONS[page * PAGE_SIZE + i].id).getString();
            g.drawString(font, font.plainSubstrByWidth(label, maxLabel), x, y + i * 24 + 6, 0xFFF5F7F8, false);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }
}
