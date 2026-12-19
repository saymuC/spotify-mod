package com.saymuc.spotifymod.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The Spotify main screen: now-playing (cover, title, synced lyrics, seekable progress) on top,
 * transport controls in the middle, and a search box feeding a scrollable result list. Opened by
 * the keybind or {@code /spotify ui}. When no account is connected it offers a "Conectar" button.
 */
public class SpotifyScreen extends Screen {
	private static final int MARGIN = 10;
	private static final int PANEL_TOP = 26;
	private static final int PANEL_H = 92;
	private static final int COVER = 46;
	private static final int ROW_H = 32;
	/** Vertical distance between lyric lines; also how far they travel per line. */
	private static final int LINE_H = 13;

	private final SpotifyService spotify = SpotifyModClient.spotify();

	private EditBox searchBox;
	private ResultList list;
	private SeekSlider seekSlider;
	private Button playPauseButton;
	private Button shuffleButton;

	private String searchText = "";
	private List<SearchItem> results = List.of();
	private String status = "";

	private int left;
	private int right;
	private int controlsY;
	private int searchY;
	private int listTop;
	private int lyricsX;
	private int lyricsTop;
	private int lyricsBottom;
	/** How wide the lyrics column is; long phrases need room, so it takes most of the right half. */
	private int lyricsW;

	public SpotifyScreen() {
		super(Component.literal("Spotify"));
	}

	@Override
	protected void init() {
		left = MARGIN;
		right = this.width - MARGIN;
		controlsY = PANEL_TOP + PANEL_H + 6;
		searchY = controlsY + 24;
		listTop = searchY + 24;
		// The lyrics take most of the right half; the cap only keeps the title column usable.
		lyricsW = Math.min(Mth.clamp((right - left) * 62 / 100, 160, 700), Math.max(160, right - left - 150));
		lyricsX = right - 8 - lyricsW;
		lyricsTop = PANEL_TOP + 8;
		lyricsBottom = PANEL_TOP + PANEL_H - 26;

		if (!spotify.isConnected()) {
			this.addRenderableWidget(Button.builder(Component.literal("Conectar ao Spotify"),
							b -> SpotifyModClient.connectFromUi())
					.bounds(this.width / 2 - 100, PANEL_TOP + PANEL_H / 2 + 20, 200, 20).build());
			return;
		}

		seekSlider = new SeekSlider();
		this.addRenderableWidget(seekSlider);

		int cy = controlsY;
		this.addRenderableWidget(Button.builder(Component.literal("⏮"), b -> spotify.previous())
				.bounds(left, cy, 20, 20).build());
		playPauseButton = Button.builder(Component.literal("▶"), b -> togglePlay())
				.bounds(left + 24, cy, 20, 20).build();
		this.addRenderableWidget(playPauseButton);
		this.addRenderableWidget(Button.builder(Component.literal("⏭"), b -> spotify.next())
				.bounds(left + 48, cy, 20, 20).build());
		this.addRenderableWidget(new VolumeSlider(left + 76, cy, 120, 20));
		shuffleButton = Button.builder(shuffleLabel(), b -> toggleShuffle())
				.bounds(left + 204, cy, 90, 20).build();
		this.addRenderableWidget(shuffleButton);

		searchBox = new EditBox(this.font, left, searchY, right - left - 64, 20, Component.literal("Buscar"));
		searchBox.setMaxLength(200);
		searchBox.setHint(Component.literal("Busque uma música, álbum ou playlist...").withStyle(ChatFormatting.DARK_GRAY));
		searchBox.setValue(searchText);
		searchBox.setResponder(s -> searchText = s);
		this.addRenderableWidget(searchBox);
		this.addRenderableWidget(Button.builder(Component.literal("Buscar"), b -> doSearch())
				.bounds(right - 60, searchY, 60, 20).build());

		list = new ResultList(this.minecraft, right - left, this.height - listTop - 8, listTop);
		list.updateSizeAndPosition(right - left, this.height - listTop - 8, left, listTop);
		list.setResults(results);
		this.addRenderableWidget(list);
	}

	private void togglePlay() {
		if (spotify.state().playing()) spotify.pause();
		else spotify.resume();
	}

	private void toggleShuffle() {
		spotify.setShuffle(!spotify.isShuffle());
		if (shuffleButton != null) shuffleButton.setMessage(shuffleLabel());
	}

	private Component shuffleLabel() {
		return Component.literal("Shuffle: " + (spotify.isShuffle() ? "ON" : "OFF"));
	}

	/** Enter in the search box searches, instead of requiring a click on the button. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (searchBox != null && searchBox.isFocused()
				&& (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
			doSearch();
			return true;
		}
		return super.keyPressed(event);
	}

	private void doSearch() {
		String query = searchBox.getValue().trim();
		if (query.isEmpty()) return;
		status = "Buscando \"" + query + "\"...";
		results = List.of();
		if (list != null) list.setResults(results);
		spotify.search(query, items -> {
			results = items;
			status = items.isEmpty() ? "Nenhum resultado." : "";
			if (list != null) list.setResults(items);
			for (SearchItem item : items)
				if (!item.imageUrl().isEmpty()) spotify.loadImage(item.imageUrl());
		});
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (!spotify.isConnected()) {
			graphics.fill(left, PANEL_TOP, right, PANEL_TOP + PANEL_H, 0x90000000);
			graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
			graphics.drawCenteredString(this.font,
					Component.literal("Conecte sua conta para ouvir Spotify no jogo.").withStyle(ChatFormatting.GRAY),
					this.width / 2, PANEL_TOP + 18, 0xFFA0A0A0);
			super.render(graphics, mouseX, mouseY, partialTick);
			return;
		}

		PlaybackState state = spotify.state();
		spotify.ensureLyrics();
		renderNowPlaying(graphics, state);
		if (seekSlider != null) seekSlider.sync();
		if (playPauseButton != null) playPauseButton.setMessage(Component.literal(state.playing() ? "⏸" : "▶"));
		if (shuffleButton != null) shuffleButton.setMessage(shuffleLabel());

		super.render(graphics, mouseX, mouseY, partialTick);

		if ((list == null || !list.hasResults()) && !status.isEmpty())
			graphics.drawCenteredString(this.font, Component.literal(status),
					this.width / 2, listTop + 24, 0xFFA0A0A0);
	}

	private void renderNowPlaying(GuiGraphics graphics, PlaybackState state) {
		graphics.fill(left, PANEL_TOP, right, PANEL_TOP + PANEL_H, 0x90000000);

		int cx = left + 6;
		int cy = PANEL_TOP + (PANEL_H - COVER) / 2;
		Identifier cover = state.uri().isEmpty() ? null : CoverTextures.get(state.uri());
		if (cover != null) {
			graphics.blit(cover, cx, cy, cx + COVER, cy + COVER, 0f, 1f, 0f, 1f);
		} else {
			graphics.fill(cx, cy, cx + COVER, cy + COVER, 0xFF202020);
		}

		int tx = cx + COVER + 8;
		int maxW = lyricsX - 8 - tx;
		if (state.uri().isEmpty()) {
			graphics.drawString(this.font, Component.literal("Nada tocando"), tx, cy + 16, 0xFFA0A0A0);
			return;
		}
		graphics.drawString(this.font, Component.literal(trim(state.title(), maxW)), tx, cy + 12, 0xFFFFFFFF);
		graphics.drawString(this.font, Component.literal(trim(state.artist(), maxW)), tx, cy + 24, 0xFFA0A0A0);
		if (state.buffering())
			graphics.drawString(this.font, Component.literal("Carregando..."), tx, cy + 36, 0xFFFFC04D);
		renderLyrics(graphics, state);
	}

	/**
	 * Draws the synced lyrics beside the track name: the line being sung sits in the middle, bright,
	 * while the neighbouring ones slide past it and fade out. A line too long for the column is
	 * wrapped at word boundaries (never inside a word) and drawn centred, as a block.
	 */
	private void renderLyrics(GuiGraphics graphics, PlaybackState state) {
		Lyrics lyrics = spotify.lyrics();
		if (lyrics == null || !lyrics.uri().equals(state.uri())) return;

		int middle = (lyricsTop + lyricsBottom) / 2;
		if (lyrics.lines().isEmpty()) {
			if (!lyrics.searching())
				graphics.drawCenteredString(this.font, Component.literal("Sem letra"),
						lyricsX + lyricsW / 2, middle - 4, 0x66A0A0A0);
			return;
		}

		graphics.enableScissor(lyricsX, lyricsTop, lyricsX + lyricsW, lyricsBottom);
		double cursor = lyrics.cursorAt(state.positionMs());
		int first = (int) Math.floor(cursor) - 1;
		for (int i = first; i <= first + 3; i++) {
			if (i < 0 || i >= lyrics.lines().size()) continue;
			double distance = i - cursor;
			double away = Math.abs(distance);
			if (away > 2.2) continue;

			// Slides away and shrinks as it leaves the middle; fades out with the same distance.
			float scale = 1f - 0.25f * (float) Math.min(1, away / 1.2);
			int alpha = (int) Math.round(255 * Math.max(0, Math.min(1, 1 - (away - 0.5) / 1.7)));
			int color = (alpha << 24) | (away < 0.5 ? 0xFFFFFF : 0xBFC6D0);
			List<String> rows = TextWrap.wrap(lyrics.lines().get(i).text(),
					(int) ((lyricsW - 12) / scale), this.font::width);

			// The wrapped rows travel together, centred on the slot this line occupies.
			float top = middle + (float) (distance * LINE_H) - (rows.size() - 1) * LINE_H / 2f
					- this.font.lineHeight / 2f * scale;
			graphics.pose().pushMatrix();
			graphics.pose().translate(lyricsX + lyricsW / 2f, top);
			graphics.pose().scale(scale);
			for (int r = 0; r < rows.size(); r++)
				graphics.drawString(this.font, rows.get(r), -this.font.width(rows.get(r)) / 2,
						(int) (r * LINE_H / scale), color, false);
			graphics.pose().popMatrix();
		}
		graphics.disableScissor();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static String trim(String text, int maxWidth) {
		return Minecraft.getInstance().font.plainSubstrByWidth(text, maxWidth);
	}

	private static String time(long ms) {
		long total = ms / 1000;
		return String.format("%d:%02d", total / 60, total % 60);
	}

	/**
	 * The clickable progress bar. Seeking happens on release, not in {@link #applyValue()}: the
	 * parent calls that on every {@code setValue}, including our own per-frame sync, which would
	 * mark the bar as being dragged by the user and freeze it forever.
	 */
	private final class SeekSlider extends AbstractSliderButton {
		private boolean userSeeking;

		private SeekSlider() {
			super(left + 6, PANEL_TOP + PANEL_H - 18, (right - left) - 12, 16, Component.empty(), 0);
			updateMessage();
		}

		@Override
		protected void applyValue() {
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			userSeeking = true;
			super.onClick(event, doubleClick);
		}

		@Override
		public void onRelease(MouseButtonEvent event) {
			userSeeking = false;
			long duration = spotify.state().durationMs();
			if (duration > 0) spotify.seek((long) (this.value * duration));
			super.onRelease(event);
		}

		@Override
		protected void updateMessage() {
			long duration = spotify.state().durationMs();
			setMessage(Component.literal(time((long) (this.value * duration)) + " / " + time(duration)));
		}

		private void sync() {
			if (userSeeking) return;
			long duration = spotify.state().durationMs();
			setValue(duration > 0 ? (double) spotify.state().positionMs() / duration : 0);
		}
	}

	private final class VolumeSlider extends AbstractSliderButton {
		private VolumeSlider(int x, int y, int width, int height) {
			super(x, y, width, height, Component.empty(), spotify.state().volume() / 100.0);
			updateMessage();
		}

		@Override
		protected void applyValue() {
			spotify.setVolume((int) Math.round(this.value * 100));
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal("Volume: " + (int) Math.round(this.value * 100) + "%"));
		}
	}

	/** Scrollable list of search results: thumbnail, title, subtitle. A click loads the URI. */
	private static final class ResultList extends ObjectSelectionList<ResultList.Entry> {
		private ResultList(Minecraft minecraft, int width, int height, int y) {
			super(minecraft, width, height, y, ROW_H);
		}

		@Override
		public int getRowWidth() {
			return getWidth() - 16;
		}

		private boolean hasResults() {
			return getItemCount() > 0;
		}

		private void setResults(List<SearchItem> items) {
			clearEntries();
			for (SearchItem item : items) addEntry(new Entry(item));
		}

		private static final class Entry extends ObjectSelectionList.Entry<Entry> {
			private final SearchItem item;

			private Entry(SearchItem item) {
				this.item = item;
			}

			@Override
			public Component getNarration() {
				return Component.literal(item.title());
			}

			@Override
			public void renderContent(GuiGraphics graphics, int mouseX, int mouseY, boolean hovered, float partialTick) {
				int x = getContentX();
				int y = getContentY();
				int h = getContentHeight();
				int size = h - 4;
				if (hovered) graphics.fill(x, y, x + getContentWidth(), y + h, 0x40FFFFFF);

				Identifier thumb = item.imageUrl().isEmpty() ? null : CoverTextures.get(item.imageUrl());
				if (thumb != null) {
					graphics.blit(thumb, x + 2, y + 2, x + 2 + size, y + 2 + size, 0f, 1f, 0f, 1f);
				} else {
					graphics.fill(x + 2, y + 2, x + 2 + size, y + 2 + size, 0xFF202020);
				}

				int tx = x + 2 + size + 6;
				int btn = 16;
				int btnX = x + getContentWidth() - btn - 4;
				int btnY = y + (h - btn) / 2;
				int maxW = btnX - 6 - tx;
				graphics.drawString(Minecraft.getInstance().font, Component.literal(trim(item.title(), maxW)), tx, y + 5, 0xFFFFFFFF);
				graphics.drawString(Minecraft.getInstance().font,
						Component.literal(trim(item.subtitle(), maxW)), tx, y + 17, 0xFFA0A0A0);

				// Play button in the far-right corner (the whole row is clickable too).
				graphics.fill(btnX, btnY, btnX + btn, btnY + btn, hovered ? 0x60FFFFFF : 0x40000000);
				graphics.drawString(Minecraft.getInstance().font, Component.literal("▶"), btnX + 5, btnY + 4, 0xFFFFFFFF);
			}

			@Override
			public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
				if (event.button() == 0) {
					// Starting a track has no other visible effect on screen, so confirm it with a
					// toast (successive toasts replace each other, they don't stack up).
					SpotifyModClient.spotify().play(item.uri(), ex -> {
						if (ex == null) SpotifyModClient.showToast(Component.literal("Tocando: " + item.title()));
					});
					return true;
				}
				return false;
			}
		}
	}
}
