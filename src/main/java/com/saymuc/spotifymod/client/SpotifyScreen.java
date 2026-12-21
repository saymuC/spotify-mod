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
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The Spotify main screen: now-playing (cover, title, synced lyrics, seekable progress) on top,
 * transport controls, the search/playlist toggle and, in the library, a filter box, above a
 * scrollable list. The "Playlist" side lists the account's playlists and opens one into its
 * tracks. Opened by the
 * keybind or {@code /spotify ui}. When no account is connected it offers a "Conectar" button.
 */
public class SpotifyScreen extends Screen {
	private static final int MARGIN = 10;
	private static final int PANEL_TOP = 26;
	private static final int PANEL_H = 96;
	private static final int COVER = 58;
	private static final int ROW_H = 32;
	/** Between the wrapped rows of one phrase, kept tight so a 3-row phrase stays a compact block. */
	private static final int LYRIC_ROW_H = 11;
	/** Breathing room between one phrase and the next, on top of their own wrapped height. */
	private static final int LYRIC_GAP = 6;

	/** Which content the lower half shows: the search results, the playlists, or one opened playlist. */
	private enum Mode { SEARCH, LIBRARY, PLAYLIST }

	private boolean partyWidgets,audiusWidgets;
    private java.util.UUID audioRoom;
    private Button previousButton,nextButton,audioRetry;
	private final SpotifyService spotify = SpotifyModClient.spotify();

	private EditBox searchBox;
	private EditBox filterBox;
	private ResultList list;
	private SeekSlider seekSlider;
	private Button playPauseButton;
	private Button shuffleButton;
	private Button playlistPlay,playlistShuffle;
	private boolean playlistStarting;
	private VolumeSlider volumeSlider;
	private double preservedScroll;
	private boolean refreshOnReopen;
	private static SpotifyScreen worldScreen;

	private String searchText = "";
	private String filterText = "";
	private List<SearchItem> results = List.of();
	/** The whole library Spotify returned; {@link #filterText} narrows it down into {@link #results}. */
	private List<SearchItem> libraryItems = List.of();
	private LookupResult.Status libraryStatus = LookupResult.Status.SUCCESS;
	private boolean libraryLoading;
	private boolean connectedWidgets, premiumWidgets;
	private String status = "";

	private Mode mode = Mode.SEARCH;
	/** Name and cover of the playlist currently open, shown above its tracks. */
	private String openName = "";
	private String openImage = "";
	private String openUri = "";
	private Mode playlistOrigin = Mode.LIBRARY;
	private List<SearchItem> savedSearch = List.of();
	private double savedSearchScroll;
	private double savedLibraryScroll;
	/** Bumped on every list request so a slow answer cannot overwrite a newer one. */
	private int request;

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
	/** The lyrics the cached line layout belongs to, and the column width it was measured at. */
	private Lyrics laidOut;
	private int laidOutWidth;
	private double[] centresCache = new double[0];

	public SpotifyScreen() {
		super(Component.literal("Spotify"));
	}
	static SpotifyScreen forWorld() {
		if (worldScreen == null) worldScreen = new SpotifyScreen();
		return worldScreen;
	}
	static void resetWorld() {
		if (worldScreen != null) worldScreen.request++;
		worldScreen = null;
	}
	@Override public void removed() {
		if (list != null) preservedScroll = list.scrollAmount();
		refreshOnReopen=mode!=Mode.SEARCH;
        if(refreshOnReopen) {
            // Closed views release their private metadata; the bounded service cache owns retention.
            request++;
            results=libraryItems=List.of();
            if(list!=null)list.setResults(List.of());
            list=null;
            libraryLoading=false;
        }
        super.removed();
	}
	@Override public void onClose() { minecraft.setScreen(null); }

	@Override
	protected void init() {
        boolean nextAudius=PartyClient.get().audius();
        java.util.UUID nextAudioRoom=nextAudius?PartyClient.get().room().id():null;
        if(audiusWidgets!=nextAudius||!java.util.Objects.equals(audioRoom,nextAudioRoom)){
            request++;mode=Mode.SEARCH;results=savedSearch=libraryItems=List.of();searchText=status=filterText=openUri=openName=openImage="";
            preservedScroll=savedSearchScroll=savedLibraryScroll=0;refreshOnReopen=false;libraryLoading=false;playlistStarting=false;list=null;
        }
        audiusWidgets=nextAudius;audioRoom=nextAudioRoom;
        partyWidgets=PartyClient.get().active();
        premiumWidgets=spotify.hasPremium();
        if(partyWidgets&&(audiusWidgets||!spotify.hasPremium())&&mode!=Mode.SEARCH){mode=Mode.SEARCH;results=List.of();searchText="";}
		if (list != null) preservedScroll = list.scrollAmount();
		left = MARGIN;
		right = this.width - MARGIN;
		controlsY = PANEL_TOP + PANEL_H + 6;
		searchY = controlsY + 24;
		listTop = searchY + 24;
		// The lyrics take most of the right half; the cap only keeps the title column usable.
		lyricsW = Math.min(Mth.clamp((right - left) * 60 / 100, 160, 700), Math.max(160, right - left - 150));
		lyricsX = right - 8 - lyricsW;
		lyricsTop = PANEL_TOP + 8;
		lyricsBottom = PANEL_TOP + PANEL_H - 26;

		boolean connected = spotify.playerMenusAllowed();
		if (connectedWidgets != connected) {
			// Also reset when an asynchronous connection transition coincides with a resize.
			request++;
			mode = Mode.SEARCH;
			refreshOnReopen=false;
			playlistStarting=false;
			openName = openImage = openUri = searchText = filterText = status = "";
			preservedScroll = savedSearchScroll = savedLibraryScroll = 0; savedSearch = List.of();
			results = libraryItems = List.of();
			libraryLoading = false;
		}
		connectedWidgets = connected;
		searchBox = null;
		filterBox = null;
		list = null;
		seekSlider = null;
		playPauseButton = null;
		shuffleButton = null;
        audioRetry=null;
		playlistPlay=playlistShuffle=null;
		volumeSlider = null;
		var roomsButton=addRenderableWidget(Button.builder(Component.literal("Salas de música"), b->PartyClient.get().open(this))
                .bounds(Math.max(left,right-227),4,106,20).build());
        roomsButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Salas de música")));
        this.addRenderableWidget(Button.builder(Component.literal("Configurações"),
						b -> this.minecraft.setScreen(new SpotifySettingsScreen(this)))
				.bounds(Math.max(left, right - 118), 4, 94, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("X").withStyle(ChatFormatting.RED), b -> onClose())
				.bounds(right - 20, 4, 20, 20).build());
		if (!connectedWidgets) {
			this.addRenderableWidget(Button.builder(Component.literal("Conectar ao Spotify"),
							b -> SpotifyModClient.connectFromUi())
					.bounds(this.width / 2 - 100, PANEL_TOP + PANEL_H / 2 + 20, 200, 20).build());
			return;
		}

		seekSlider = new SeekSlider();
		this.addRenderableWidget(seekSlider);

		int cy = controlsY;
		previousButton=this.addRenderableWidget(Button.builder(Component.literal("⏮"), b -> spotify.previous())
				.bounds(left, cy, 20, 20).build());
		playPauseButton = Button.builder(Component.literal("▶"), b -> togglePlay())
				.bounds(left + 24, cy, 20, 20).build();
		this.addRenderableWidget(playPauseButton);
		nextButton=this.addRenderableWidget(Button.builder(Component.literal("⏭"), b -> spotify.next())
				.bounds(left + 48, cy, 20, 20).build());
		int available = Math.max(56, right - left - 76 - 92 - 76 - 8);
		int volumeW = Math.min(120, available);
		volumeSlider = new VolumeSlider(left + 76, cy, volumeW, 20);
		this.addRenderableWidget(volumeSlider);
		shuffleButton = Button.builder(shuffleLabel(), b -> toggleShuffle())
				.bounds(left + 80 + volumeW, cy, 72, 20).build();
		this.addRenderableWidget(shuffleButton);
        shuffleButton.active=!PartyClient.get().active();
        if(audiusWidgets){
            shuffleButton.visible=false;
            audioRetry=addRenderableWidget(Button.builder(Component.literal("Tentar áudio"),b->PartyClient.get().retryAudius())
                .bounds(left+80+volumeW,cy,82,20).build());
            audioRetry.visible=PartyClient.get().audiusUnavailable();
        }

		// A single button to the right of the controls toggles search <-> playlists: one control, so
		// it cannot end up sitting on top of the shuffle button, and it costs no vertical space.
		if(!audiusWidgets)this.addRenderableWidget(tab()).active=!PartyClient.get().localGuest();

		if (mode == Mode.SEARCH) {
			searchBox = new EditBox(this.font, left, searchY, right - left - 64, 20, Component.literal("Buscar"));
			searchBox.setMaxLength(200);
			searchBox.setHint(Component.literal(audiusWidgets?"Buscar faixa ou artista no Audius...":PartyClient.get().localGuest()?"Cole o link de uma faixa Spotify...":"Busque uma música, álbum ou playlist...").withStyle(ChatFormatting.DARK_GRAY));
			searchBox.setValue(searchText);
			searchBox.setResponder(s -> searchText = s);
			this.addRenderableWidget(searchBox);
			this.addRenderableWidget(Button.builder(Component.literal(!audiusWidgets&&PartyClient.get().localGuest()?"Enviar":"Buscar"), b -> doSearch())
					.bounds(right - 60, searchY, 60, 20).build());
		} else if (mode == Mode.PLAYLIST) {
			playlistPlay=addRenderableWidget(Button.builder(Component.literal("▶"), b -> playOpenPlaylist(false))
					.bounds(right-46,searchY,20,20).build());
			playlistShuffle=addRenderableWidget(Button.builder(playlistShuffleLabel(), b -> playOpenPlaylist(!spotify.isShuffle()))
					.bounds(right-22,searchY,22,20).build());
			playlistPlay.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Tocar playlist em ordem")));
			playlistShuffle.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Alternar reprodução aleatória da playlist")));
			setPlaylistStarting(playlistStarting);
		} else if (mode == Mode.LIBRARY) {
			// A filter over the user's own playlists, which is what the search box does for the
			// whole of Spotify. It narrows the already-loaded list locally, so it is instant.
			filterBox = new EditBox(this.font, left, searchY, right - left, 20, Component.literal("Filtrar"));
			filterBox.setMaxLength(100);
			filterBox.setHint(Component.literal("Filtrar suas playlists...").withStyle(ChatFormatting.DARK_GRAY));
			filterBox.setValue(filterText);
			filterBox.setResponder(text -> {
				filterText = text;
				applyFilter();
			});
			this.addRenderableWidget(filterBox);
		}

		list = new ResultList(this.minecraft, right - left, this.height - listTop - 8, listTop);
		list.updateSizeAndPosition(right - left, this.height - listTop - 8, left, listTop);
		list.onPick = this::pick;
		list.glyph = mode == Mode.LIBRARY ? "›" : PartyClient.get().active()?"+":"▶";
		// Rows ask for their cover as they scroll into view; see Entry.renderContent.
		list.loadImage = audiusWidgets?url->{}:spotify::loadImage;
		list.playback=spotify::viewState;
		list.setResults(results);
		list.setScrollAmount(preservedScroll);
		this.addRenderableWidget(list);
        if(refreshOnReopen) {
            refreshOnReopen=false;
            if(mode==Mode.LIBRARY)loadLibrary();
            else if(mode==Mode.PLAYLIST&&!openUri.isEmpty())loadPlaylistTracks(openUri);
        }
    }

	private void togglePlay() {
		spotify.togglePlayback();
	}

	private void toggleShuffle() {
        if(PartyClient.get().active())return;
		String playlist=spotify.playingPlaylist();
		if(!playlist.isEmpty()) {
			if(playlist.equals(openUri))playOpenPlaylist(!spotify.isShuffle());
			else spotify.playPlaylist(playlist,!spotify.isShuffle(),ex->{
				if(ex!=null)SpotifyModClient.showToast(Component.literal("Falha ao alterar shuffle: "+ex.getMessage()).withStyle(ChatFormatting.RED));
			});
		} else spotify.setShuffle(!spotify.isShuffle());
		if (shuffleButton != null) shuffleButton.setMessage(shuffleLabel());
	}

	private Component shuffleLabel() {
		return Component.literal("Shuffle: " + (spotify.isShuffle() ? "ON" : "OFF"));
	}

	/** Enter in the search box searches, instead of requiring a click on the button. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		boolean typing = searchBox != null && searchBox.isFocused() || filterBox != null && filterBox.isFocused();
		if(!typing&&SpotifyKeys.Action.ROOMS.mapping.matches(event)){PartyClient.get().open(this);return true;}
        if (!typing && SpotifyKeys.Action.OPEN.mapping.matches(event)) { onClose(); return true; }
		if (searchBox != null && searchBox.isFocused()
				&& (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
			doSearch();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (SpotifyKeys.Action.OPEN.mapping.matchesMouse(event) && event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			onClose(); return true;
		}
		return super.mouseClicked(event,doubleClick);
	}

	private void doSearch() {
		String query = searchBox.getValue().trim();
		if (query.isEmpty()) return;
        if(!audiusWidgets&&PartyClient.get().localGuest()){
            if(PartyClient.get().suggest(query)){searchBox.setValue("");status="Sugestão enviada ao Host.";}
            return;
        }
		setFocused(null);
		searchBox.setFocused(false);
		preservedScroll = 0;
		status = "Buscando \"" + query + "\"...";
		results = List.of();
		if (list != null) list.setResults(results);
		int id = ++request;
		java.util.function.Consumer<LookupResult<SearchItem>> complete=result -> {
			if (id != request) return;
			results = result.items();
			status = switch (result.status()) {
				case FAILED -> "Falha na busca. Tente novamente.";
				case PARTIAL -> "Resultados parciais. Algumas buscas falharam.";
				case SUCCESS -> results.isEmpty() ? "Nenhum resultado." : "";
			};
			if (list != null) {double scroll=list.scrollAmount();list.setResults(results);list.setScrollAmount(scroll);}
			if (result.status() == LookupResult.Status.PARTIAL)
				SpotifyModClient.showToast(Component.literal(status));
		};
        if(audiusWidgets)PartyClient.get().audiusSearch(query,complete);else spotify.search(query,complete);
	}

	/** Switches the lower half between the search, the playlist list and an opened playlist. */
	private void setMode(Mode target) {
		if(mode==Mode.SEARCH&&target==Mode.LIBRARY){savedSearch=results;savedSearchScroll=list==null?0:list.scrollAmount();}
		mode = target;
		playlistStarting=false;
		list = null; preservedScroll = 0;
		openName = "";
		openImage = ""; openUri = "";
		results = target==Mode.SEARCH?savedSearch:List.of();
		libraryItems=List.of();
		if(target==Mode.SEARCH)preservedScroll=savedSearchScroll;
		status = "";
		// Discard any in-flight answer for the mode we are leaving: otherwise a slow library
		// response would repaint the search view with playlists.
		request++;
		rebuildWidgets();
		if (target == Mode.LIBRARY) loadLibrary();
	}

	/** The one button that switches between search and the playlists; it names where it goes. */
	private Button tab() {
		boolean inLibrary = mode != Mode.SEARCH;
		return Button.builder(Component.literal(inLibrary ? "Voltar" : "Playlist"),
						b -> {if(mode==Mode.PLAYLIST)backFromPlaylist();else setMode(inLibrary ? Mode.SEARCH : Mode.LIBRARY);})
				.bounds(right - 92, controlsY, 92, 20).build();
	}

	private void loadLibrary() {
		double restoreScroll=preservedScroll;
		libraryItems = List.of();
		libraryStatus = LookupResult.Status.SUCCESS;
		libraryLoading = true;
		status = "Carregando suas playlists...";
		int id = ++request;
		spotify.library(result -> {
			if (id != request) return;
			libraryLoading = false;
			libraryItems = result.items();
			libraryStatus = result.status();
			double scroll=list==null?0:list.scrollAmount();
			applyFilter();
			if(list!=null)list.setScrollAmount(Math.max(scroll,restoreScroll));
			if (libraryStatus == LookupResult.Status.PARTIAL)
				SpotifyModClient.showToast(Component.literal(status));
		});
	}

	/** Narrows the already-loaded library to the names containing the filter text; no network. */
	private void applyFilter() {
		String query = filterText.trim().toLowerCase(Locale.ROOT);
		List<SearchItem> shown = query.isEmpty() ? libraryItems : libraryItems.stream()
				.filter(item -> item.title().toLowerCase(Locale.ROOT).contains(query)).toList();
		results = shown;
		if (list != null) list.setResults(shown);
		status = LibraryView.status(libraryLoading, libraryStatus, libraryItems.isEmpty(), shown.isEmpty());
	}

	private void openPlaylist(SearchItem playlist) {
		playlistOrigin = mode;
		if (mode == Mode.SEARCH) { savedSearch = results; savedSearchScroll = list == null ? 0 : list.scrollAmount(); }
		else if(mode==Mode.LIBRARY)savedLibraryScroll=list==null?0:list.scrollAmount();
		libraryItems=List.of();
		mode = Mode.PLAYLIST;
		playlistStarting=false;
		list = null; preservedScroll = 0;
		openUri = playlist.uri();
		openName = playlist.title();
		openImage = playlist.imageUrl();
		results = List.of();
		status = "Carregando playlist...";
		rebuildWidgets();
		if (!openImage.isEmpty()) spotify.loadImage(openImage);

		loadPlaylistTracks(playlist.uri());
	}

	private void loadPlaylistTracks(String uri) {
		double restoreScroll=preservedScroll;
		status="Carregando playlist...";
		int id = ++request;
		spotify.playlistTracks(uri, result -> {
			if (id != request) return;
			results = result.items();
			status = switch (result.status()) {
				case FAILED -> "Falha ao carregar playlist.";
				case PARTIAL -> "Playlist parcial. Algumas faixas falharam.";
				case SUCCESS -> results.isEmpty() ? "Playlist vazia." : "";
			};
			if (list != null) {double scroll=list.scrollAmount();list.setResults(results);list.setScrollAmount(Math.max(scroll,restoreScroll));}
			if (result.status() == LookupResult.Status.PARTIAL)
				SpotifyModClient.showToast(Component.literal(status));
		});
	}

	/** A row was clicked: in the library a playlist opens, anywhere else the URI plays. */
	private void pick(SearchItem item) {
		if (mode == Mode.LIBRARY || item.uri().startsWith("spotify:playlist:")) openPlaylist(item);
		else play(item);
	}

	private void backFromPlaylist() {
		request++;
		mode = playlistOrigin; playlistStarting=false; list = null; preservedScroll = 0;
		openUri = openName = openImage = ""; status = "";
		if (mode == Mode.SEARCH) { results = savedSearch; preservedScroll = savedSearchScroll; }
		else {results=libraryItems=List.of();preservedScroll=savedLibraryScroll;}
		rebuildWidgets();
		if(mode==Mode.LIBRARY)loadLibrary();
	}

	private Component playlistShuffleLabel() {
		return Component.literal("⇄").withStyle(spotify.isShuffle()&&openUri.equals(spotify.playingPlaylist())
				?ChatFormatting.GREEN:ChatFormatting.WHITE);
	}

	private void setPlaylistStarting(boolean starting) {
		playlistStarting=starting;
		if(playlistPlay!=null)playlistPlay.active=!starting&&!PartyClient.get().active();
		if(playlistShuffle!=null)playlistShuffle.active=!starting&&!PartyClient.get().active();
	}
	private void playOpenPlaylist(boolean shuffle) {
		if(openUri.isEmpty()||playlistStarting)return;
		String uri=openUri,name=openName;
		setPlaylistStarting(true);
		spotify.playPlaylist(uri,shuffle,ex->{
			if(uri.equals(openUri))setPlaylistStarting(false);
			SpotifyModClient.showToast(Component.literal(ex==null?"Tocando playlist: "+name:
					"Falha ao iniciar playlist: "+(ex.getMessage()==null?"Tente novamente.":ex.getMessage()))
					.withStyle(ex==null?ChatFormatting.GREEN:ChatFormatting.RED));
		});
	}

	private void play(SearchItem item) {
        if(PartyClient.get().add(item))return;
		// Starting something has no other visible effect on screen, so confirm it with a toast
		// (successive toasts replace each other, they don't stack up).
		// shortcut: a track picked inside a playlist plays on its own instead of resuming the
		// playlist at that point — librespot's Player.load has no start-at-track overload.
		playlistStarting=false;
		spotify.play(item.uri(), ex -> {
			if (ex == null) SpotifyModClient.showToast(Component.literal("Carregando: " + item.title()));
			else SpotifyModClient.showToast(Component.literal(ex.getMessage() == null ? "Falha ao iniciar reprodução."
					: ex.getMessage()).withStyle(ChatFormatting.RED));
		});
	}

	/** The strip above the list: what it shows, and the opened playlist's cover and name. */
	private void renderContentHeader(GuiGraphics graphics) {
		if (mode == Mode.PLAYLIST) {
			int x = left;
			if (!openImage.isEmpty()) spotify.loadImage(openImage);
			Identifier cover = openImage.isEmpty() ? null : CoverTextures.get(openImage);
			if (cover != null) {
				graphics.blit(cover, x, searchY + 1, x + 18, searchY + 19, 0f, 1f, 0f, 1f);
				x += 24;
			}
			graphics.drawString(this.font, Component.literal(trim(openName, Math.max(0,right - 50 - x))), x, searchY + 6, 0xFFFFFFFF);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		// Login/disconnect can finish while this screen is open.
		if (connectedWidgets != (spotify.playerMenusAllowed())||partyWidgets!=PartyClient.get().active()||premiumWidgets!=spotify.hasPremium()||audiusWidgets!=PartyClient.get().audius()||audiusWidgets&&!java.util.Objects.equals(audioRoom,PartyClient.get().room().id())) rebuildWidgets();
		if (!connectedWidgets) {
			graphics.fill(left, PANEL_TOP, right, PANEL_TOP + PANEL_H, 0x90000000);

			graphics.drawCenteredString(this.font,
					Component.literal("Conecte Spotify Premium para ouvir, ou entre em uma sala.").withStyle(ChatFormatting.GRAY),
					this.width / 2, PANEL_TOP + 18, 0xFFA0A0A0);
			super.render(graphics, mouseX, mouseY, partialTick);
			return;
		}

		PlaybackState state = spotify.viewState();
        if(PartyClient.get().active())graphics.drawString(font,trim("Sala: "+PartyClient.get().room().name()+(audiusWidgets?" · Audius":spotify.hasPremium()?" · + fila":" · áudio local"),Math.max(0,right-left-229)),left,6,0xFF65D6A4);
		renderNowPlaying(graphics, state);
		boolean globalAllowed=!PartyClient.get().active()||PartyClient.get().host();
        if(previousButton!=null)previousButton.active=globalAllowed;
        if(nextButton!=null)nextButton.active=globalAllowed;
        if(playPauseButton!=null)playPauseButton.active=globalAllowed;
        if (seekSlider != null){seekSlider.active=globalAllowed;seekSlider.sync();}
		if (volumeSlider != null) {volumeSlider.active=true;volumeSlider.sync();}
		if (playPauseButton != null) playPauseButton.setMessage(Component.literal(state.playing() ? "⏸" : "▶"));
		if (shuffleButton != null) shuffleButton.setMessage(shuffleLabel());
        if(audioRetry!=null)audioRetry.visible=PartyClient.get().audiusUnavailable();
		if(playlistPlay!=null) {
			playlistPlay.active=!playlistStarting&&!PartyClient.get().active();playlistShuffle.active=!playlistStarting&&!PartyClient.get().active();
			playlistShuffle.setMessage(playlistShuffleLabel());
		}

		super.render(graphics, mouseX, mouseY, partialTick);

		renderContentHeader(graphics);
		if ((list == null || !list.hasResults()) && !status.isEmpty())
			graphics.drawCenteredString(this.font, Component.literal(status),
					this.width / 2, listTop + 24, 0xFFA0A0A0);
	}

	private void renderNowPlaying(GuiGraphics graphics, PlaybackState state) {
		graphics.fill(left, PANEL_TOP, right, PANEL_TOP + PANEL_H, 0x90000000);

		int cx = left + 6;
		int cy = PANEL_TOP + (PANEL_H - COVER) / 2;
		Identifier cover = state.uri().isEmpty() ? null : CoverTextures.get(state.uri());
        if(PartyClient.get().active()&&!spotify.hasPremium()&&state.coverId().matches("https://i\\.scdn\\.co/image/[0-9a-fA-F]{40,64}")){spotify.loadImage(state.coverId());cover=CoverTextures.get(state.coverId());}
		if (cover != null) {
			graphics.blit(cover, cx, cy, cx + COVER, cy + COVER, 0f, 1f, 0f, 1f);
		} else {
			graphics.fill(cx, cy, cx + COVER, cy + COVER, 0xFF202020);
            if(audiusWidgets)graphics.drawCenteredString(this.font,"♪",cx+COVER/2,cy+COVER/2-4,0xFFB9B9B9);
		}

		int tx = cx + COVER + 8;
		int maxW = (audiusWidgets?right:lyricsX) - 8 - tx;
		if (state.uri().isEmpty()) {
			graphics.drawString(this.font, Component.literal("Nada tocando"), tx, cy + 16, 0xFFA0A0A0);
			return;
		}
		graphics.drawString(this.font, Component.literal(trim(state.title(), maxW)), tx, cy + 12, 0xFFFFFFFF);
		graphics.drawString(this.font, Component.literal(trim(state.artist(), maxW)), tx, cy + 24, 0xFFA0A0A0);
		String health=PartyClient.get().localGuest()?PartyClient.get().localAudioLabel():spotify.connectionStatus();
        if(!health.isBlank()||state.buffering())
            graphics.drawString(this.font, Component.literal(trim(health.isBlank()?"Carregando...":health,Math.max(0,maxW))), tx, cy + 36, 0xFFFFC04D);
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
				graphics.drawCenteredString(this.font, Component.literal(lyrics.failed() ? "Falha ao buscar letra" : "Sem letra"),
						lyricsX + lyricsW / 2, middle - 4, 0x66A0A0A0);
			return;
		}

		graphics.enableScissor(lyricsX, lyricsTop, lyricsX + lyricsW, lyricsBottom);
		double[] centres = lineCentres(lyrics);
		// Per-frame position, not the tick-sampled one: the rise eases on every frame instead of
		// stepping 20 times a second, which is what read as stutter.
		double cursor = lyrics.cursorAt(spotify.framePositionMs());
		int anchor = Mth.clamp((int) Math.floor(cursor), 0, centres.length - 1);
		// The cursor is a fractional line index; its height is the matching point in the layout.
		double cursorY = centres[anchor] + (cursor - anchor)
				* (anchor + 1 < centres.length ? centres[anchor + 1] - centres[anchor] : 0);
		for (int i = anchor - 2; i <= anchor + 2; i++) {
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
			float top = middle + (float) (centres[i] - cursorY)
					- (rows.size() - 1) * LYRIC_ROW_H / 2f - this.font.lineHeight / 2f * scale;
			graphics.pose().pushMatrix();
			graphics.pose().translate(lyricsX + lyricsW / 2f, top);
			graphics.pose().scale(scale);
			for (int r = 0; r < rows.size(); r++)
				graphics.drawString(this.font, rows.get(r), -this.font.width(rows.get(r)) / 2,
						(int) (r * LYRIC_ROW_H / scale), color, false);
			graphics.pose().popMatrix();
		}
		graphics.disableScissor();
	}

	/**
	 * Where each lyric line sits vertically, measured from the first line. Every line gets as much
	 * room as it needs once wrapped, so a long phrase is never glued to the lines above and below
	 * it. It only changes when the lyrics or the column width do, so it is cached with the wrap
	 * already done rather than re-measured for every line on every frame.
	 */
	private double[] lineCentres(Lyrics lyrics) {
		if (lyrics == laidOut && lyricsW == laidOutWidth) return centresCache;
		int count = lyrics.lines().size();
		double[] centres = new double[count];
		double previous = 0;
		for (int i = 0; i < count; i++) {
			double height = TextWrap.wrap(lyrics.lines().get(i).text(), lyricsW - 12, this.font::width).size()
					* LYRIC_ROW_H;
			if (i > 0) centres[i] = centres[i - 1] + previous / 2 + LYRIC_GAP + height / 2;
			previous = height;
		}
		laidOut = lyrics;
		laidOutWidth = lyricsW;
		centresCache = centres;
		return centres;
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
			long duration = spotify.viewState().durationMs();
			if (duration > 0) spotify.seek((long) (this.value * duration));
			super.onRelease(event);
		}

		@Override
		protected void updateMessage() {
			long duration = spotify.viewState().durationMs();
			setMessage(Component.literal(time((long) (this.value * duration)) + " / " + time(duration)));
		}

		private void sync() {
			if (userSeeking) return;
			long duration = spotify.viewState().durationMs();
			setValue(duration > 0 ? (double) (PartyClient.get().localGuest()?PartyClient.get().position():spotify.framePositionMs()) / duration : 0);
		}
	}

	private final class VolumeSlider extends AbstractSliderButton {
		private boolean dragging;
		private VolumeSlider(int x, int y, int width, int height) {
			super(x, y, width, height, Component.empty(), spotify.viewState().volume() / 100.0);
			updateMessage();
		}

		@Override public void onClick(MouseButtonEvent event, boolean doubleClick) { dragging = true; super.onClick(event,doubleClick); }
		@Override public void onRelease(MouseButtonEvent event) { dragging = false; super.onRelease(event); }
		void sync() {
			double current = spotify.viewState().volume()/100.0;
			if (!dragging && this.value != current) { this.value = current; updateMessage(); }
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
		/** What a row click does; the screen sets it, since a playlist opens while a track plays. */
		private Consumer<SearchItem> onPick;
		/** The affordance drawn on every row: "›" enters a library entry, "▶" plays it. */
		private String glyph = "▶";
		/** Queues one cover download; called from a row the moment it becomes visible. */
		private Consumer<String> loadImage;
		private java.util.function.Supplier<PlaybackState> playback;

		private ResultList(Minecraft minecraft, int width, int height, int y) {
			super(minecraft, width, height, y, ROW_H);
		}

		@Override
		public int getRowWidth() {
			// Keep the rows clear of the scrollbar, drawn over the right edge of the list.
			return getWidth() - 28;
		}

		@Override
		protected boolean isOverScrollbar(double x, double y) {
			// Vanilla's 6px strip is a hard target to grab with a cursor; widen it to the 10px of
			// list to the left of the bar, so clicking and dragging the thumb actually works.
			int bar = scrollBarX();
			return x >= bar - 4 && x <= bar + 6 && y >= getY() && y < getBottom();
		}

		private boolean hasResults() {
			return getItemCount() > 0;
		}

		private void setResults(List<SearchItem> items) {
			clearEntries();
			for (SearchItem item : items) addEntry(new Entry(item, onPick, glyph, loadImage,playback));
		}

		private static final class Entry extends ObjectSelectionList.Entry<Entry> {
			private final SearchItem item;
			private final Consumer<SearchItem> onPick;
			private final String glyph;
			private final Consumer<String> loadImage;

			private final java.util.function.Supplier<PlaybackState> playback;

			private Entry(SearchItem item, Consumer<SearchItem> onPick, String glyph, Consumer<String> loadImage,
						  java.util.function.Supplier<PlaybackState> playback) {
				this.item = item;
				this.onPick = onPick;
				this.glyph = glyph;
				this.loadImage = loadImage;
				this.playback=playback;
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
				var state=playback.get();
				boolean active=PlayingIndicator.selected(item.uri(),state);
				int artX=x+17;
				if (hovered) graphics.fill(x, y, x + getContentWidth(), y + h, 0x40FFFFFF);
				if(active) {
					int baseline=y+h/2+6;
					long now=System.nanoTime();
					for(int bar=0;bar<3;bar++) {
						int height=Math.max(2,(int)Math.round(12*PlayingIndicator.height(bar,now,state.playing()&&!state.buffering())));
						graphics.fill(x+2+bar*4,baseline-height,x+5+bar*4,baseline,PlayingIndicator.GREEN);
					}
				}


				// Only rows that are actually on screen reach this, so a big playlist fetches the
				// covers the user scrolls past instead of all of them the moment it opens. The
				// service drops repeats, so asking every frame is free after the first.
				if (!item.imageUrl().isEmpty()) loadImage.accept(item.imageUrl());

				Identifier thumb = item.imageUrl().isEmpty() ? null : CoverTextures.get(item.imageUrl());
				if (thumb != null) {
					graphics.blit(thumb, artX, y + 2, artX + size, y + 2 + size, 0f, 1f, 0f, 1f);
				} else {
					// Spotify serves a couple of algorithmic playlists (an empty "DJ") with no cover
					// and no tracks to borrow one from; draw a default tile so no row looks broken.
					graphics.fill(artX, y + 2, artX + size, y + 2 + size, 0xFF202020);
					graphics.drawCenteredString(Minecraft.getInstance().font, Component.literal("♪"),
							artX + size / 2, y + 2 + size / 2 - 4, 0xFF6A6A6A);
				}

				int tx = artX + size + 6;
				int btn = 16;
				int btnX = x + getContentWidth() - btn - 4;
				int btnY = y + (h - btn) / 2;
				int maxW = btnX - 6 - tx;
				graphics.drawString(Minecraft.getInstance().font, Component.literal(trim(item.title(), Math.max(0,maxW))), tx, y + 5, active?PlayingIndicator.GREEN:0xFFFFFFFF);
				graphics.drawString(Minecraft.getInstance().font,
						Component.literal(trim(item.subtitle(), Math.max(0,maxW))), tx, y + 17, 0xFFA0A0A0);

				// Action button in the far-right corner (the whole row is clickable too).
				graphics.fill(btnX, btnY, btnX + btn, btnY + btn, hovered ? 0x60FFFFFF : 0x40000000);
				graphics.drawString(Minecraft.getInstance().font, Component.literal(item.uri().startsWith("spotify:playlist:")?"›":glyph), btnX + 5, btnY + 4, 0xFFFFFFFF);
			}

			@Override
			public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
				if (event.button() == 0) {
					onPick.accept(item);
					return true;
				}
				return false;
			}
		}
	}
}
