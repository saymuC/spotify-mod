package com.saymuc.spotifymod.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.List;

/**
 * Shown on {@code /spotify login}: lets the player open the Spotify authorization page or copy
 * the link, since a shipped mod has no console for librespot to print it to.
 */
public class SpotifyLoginScreen extends Screen {
	private final String url;
	private List<FormattedCharSequence> linkLines;
	private Button copyButton;
	private Component status = Component.literal("Abra o link e autorize a conta no navegador.");

	public SpotifyLoginScreen(String url) {
		super(Component.literal("Conectar ao Spotify"));
		this.url = url;
	}

	@Override
	protected void init() {
		int cx = this.width / 2;
		// The URL is very long, so wrap it across lines instead of clipping it.
		this.linkLines = this.font.split(Component.literal(url), this.width - 40);

		int buttonsY = this.height - 52;
		this.addRenderableWidget(Button.builder(Component.literal("Abrir no navegador"), b -> openBrowser())
				.bounds(cx - 150, buttonsY, 145, 20).build());
		this.copyButton = Button.builder(Component.literal("Copiar link"), b -> copyLink())
				.bounds(cx + 5, buttonsY, 145, 20).build();
		this.addRenderableWidget(this.copyButton);
		this.addRenderableWidget(Button.builder(Component.literal("Fechar"), b -> this.onClose())
				.bounds(cx - 75, buttonsY + 24, 150, 20).build());
	}

	private void openBrowser() {
		Util.getPlatform().openUri(URI.create(url));
		status = Component.literal("Navegador aberto — autorize e o jogo conecta sozinho.").withStyle(ChatFormatting.GREEN);
	}

	private void copyLink() {
		if (this.minecraft == null) return;
		this.minecraft.keyboardHandler.setClipboard(url);
		if (url.equals(this.minecraft.keyboardHandler.getClipboard())) {
			status = Component.literal("Link copiado com sucesso!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
			this.copyButton.setMessage(Component.literal("Copiado!").withStyle(ChatFormatting.GREEN));
		} else {
			status = Component.literal("Não foi possível copiar — use o botão Abrir no navegador.").withStyle(ChatFormatting.RED);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		super.render(graphics, mouseX, mouseY, delta);
		int cx = this.width / 2;
		graphics.drawCenteredString(this.font, this.title, cx, 16, 0xFFFFFFFF);

		// Draw the wrapped link, stopping before the buttons.
		int y = 32;
		int maxY = this.height - 78;
		for (FormattedCharSequence line : linkLines) {
			if (y + 9 > maxY) break;
			graphics.drawString(this.font, line, 20, y, 0xFF55AAFF);
			y += 10;
		}

		graphics.drawCenteredString(this.font, status, cx, this.height - 70, 0xFFFFFFFF);
	}
}
