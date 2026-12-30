package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Player preferences, appearance and an entry point for the dedicated binding editor. */
final class SpotifySettingsScreen extends Screen {
    private final Screen parent;
    private final PreferencesStore store = SpotifyModClient.preferences();
    private EditBox device;
    private String editingName;
    private Button quality, hud, overlays, lyrics, format, size, shortcutLabels, position;

    SpotifySettingsScreen(Screen parent) {
        super(Component.literal("Configurações do Spotify"));
        this.parent = parent;
        editingName = store.get().deviceName();
    }

    @Override protected void init() {
        int w = Math.min(310, width - 16);
        int x = (width - w) / 2, half = (w - 4) / 2;
        int y = Math.max(22, (height - 220) / 2);
        device = new EditBox(font, x, y + 10, w, 20, Component.literal("Nome do dispositivo"));
        device.setMaxLength(64);
        device.setValue(editingName);
        device.setResponder(value -> editingName = value);
        addRenderableWidget(device);
        quality = addRenderableWidget(Button.builder(Component.empty(), b -> {
            saveName();
            store.update(p -> p.withDevice(p.deviceName(), next(p.audioQuality(), PlayerPreferences.Quality.values())));
            refresh();
        }).bounds(x, y + 34, half, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reconectar"), b -> {
            saveName();
            SpotifyModClient.reconnectFromSettings(this);
        }).bounds(x + half + 4, y + 34, w - half - 4, 20).build());
        hud = addRenderableWidget(Button.builder(Component.empty(), b -> {
            store.update(p -> p.withHud(!p.hudEnabled())); refresh();
        }).bounds(x, y + 58, half, 20).build());
        overlays = addRenderableWidget(Button.builder(Component.empty(), b -> {
            store.update(p -> p.withScreenPlayer(!p.screenPlayerEnabled())); refresh();
        }).bounds(x + half + 4, y + 58, w - half - 4, 20).build());
        format = addRenderableWidget(Button.builder(Component.empty(), b -> {
            saveName(); minecraft.setScreen(new HudFormatsScreen(this));
        }).bounds(x, y + 82, half, 20).build());
        size = addRenderableWidget(Button.builder(Component.empty(), b -> {
            store.update(p -> p.withAppearance(p.format(), next(p.size(), PlayerPreferences.Size.values()))); refresh();
        }).bounds(x + half + 4, y + 82, w - half - 4, 20).build());
        lyrics = addRenderableWidget(Button.builder(Component.empty(), b -> {
            store.update(p -> p.withLyrics(!p.lyricsEnabled())); refresh();
        }).bounds(x, y + 106, half, 20).build());
        position=addRenderableWidget(Button.builder(Component.literal("Posicionar HUD"), b -> {
            saveName(); minecraft.setScreen(new HudEditorScreen(this));
        }).bounds(x + half + 4, y + 106, w - half - 4, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Atalhos / teclas"), b -> {
            saveName(); minecraft.setScreen(new SpotifyKeybindScreen(this));
        }).bounds(x, y + 130, half, 20).build());
        shortcutLabels=addRenderableWidget(Button.builder(Component.empty(),b->{
            store.update(p->p.withShortcutLabels(!p.shortcutLabelsEnabled()));refresh();
        }).bounds(x+half+4,y+130,w-half-4,20).build());
        addRenderableWidget(Button.builder(Component.literal("Salvar e voltar"), b -> onClose())
                .bounds(x,y+178,w,20).build());
        addRenderableWidget(Button.builder(Component.literal("Reportar erro"),b->{saveName();minecraft.setScreen(new MusicReportScreen(this));}).bounds(x,y+154,half,20).build());
        addRenderableWidget(Button.builder(Component.literal("Verificar atualizações"),b->{saveName();minecraft.setScreen(new MusicUpdatesScreen(this));}).bounds(x+half+4,y+154,w-half-4,20).build());
        refresh();
    }

    @Override public void tick(){
        boolean allowed=SpotifyModClient.spotify().playerMenusAllowed();
        if(hud!=null)for(Button control:new Button[]{hud,overlays,format,size,lyrics,shortcutLabels,position})control.active=allowed;
    }
    private void refresh() {
        tick();
        var p = store.get();
        quality.setMessage(Component.literal("Qualidade: " + switch (p.audioQuality()) {
            case NORMAL -> "Normal"; case HIGH -> "Alta"; case VERY_HIGH -> "Muito alta";
        }));
        hud.setMessage(Component.literal("HUD: " + on(p.hudEnabled())));
        overlays.setMessage(Component.literal("Menus: " + on(p.screenPlayerEnabled())));
        format.setMessage(Component.literal("Formato: " + switch (p.format()) {
            case COMPACT -> "Compacto"; case WIDE -> "Faixa"; case CARD -> "Cartão"; case SIMPLE -> "Simples"; case CUSTOM -> p.profile().name();
        }));
        size.setMessage(Component.literal("Tamanho: " + Math.round(p.profile().scale()*100) + "%"));
        lyrics.setMessage(Component.literal("Letras: " + on(p.lyricsEnabled())));
        shortcutLabels.setMessage(Component.literal("Rótulos das teclas: "+on(p.shortcutLabelsEnabled())));
    }

    private static String on(boolean enabled) { return enabled ? "Sim" : "Não"; }
    private static <T extends Enum<T>> T next(T current, T[] values) { return values[(current.ordinal() + 1) % values.length]; }

    private void saveName() {
        // Read the widget itself when committing, even if a platform input method
        // has updated its value since the last responder callback.
        String name = device == null ? editingName : device.getValue();
        store.update(p -> p.withDevice(name, p.audioQuality()));
        editingName = store.get().deviceName();
        if (device != null && !device.getValue().equals(editingName)) device.setValue(editingName);
    }

    @Override public void onClose() {
        saveName();
        minecraft.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xF01A2228);
        g.drawCenteredString(font, title, width / 2, 9, 0xFFF5F7F8);
        int x = (width - Math.min(310, width - 16)) / 2;
        int y = Math.max(22, (height - 220) / 2);
        g.drawString(font, "Nome do dispositivo (próxima conexão)", x, y, 0xFFB6C4C8, false);
        super.render(g, mouseX, mouseY, partialTick);
        if (y + 202 < height - 8)
            g.drawCenteredString(font, "Nome e qualidade aplicados ao reconectar.", width / 2, y + 202, 0xFFB6C4C8);
    }
}
