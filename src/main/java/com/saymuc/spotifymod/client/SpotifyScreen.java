package com.saymuc.spotifymod.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Main split player using the cross-version layout and now-playing renderer. */
public class SpotifyScreen extends Screen {
    private static final int ROW_H=PlayerScreenLayout.ROW_H;

    private enum Mode { SEARCH, LIBRARY, PLAYLIST }

	private boolean partyWidgets;
    private Button previousButton,nextButton;
	private final SpotifyService spotify = SpotifyModClient.spotify();

	private EditBox searchBox;
	private EditBox filterBox;
	private ResultList list;
	private PlayerScreenLayout layout;
    private final PlayerScreenRenderer playerRenderer=new PlayerScreenRenderer();
	private Button playPauseButton;
	private Button shuffleButton;
	private Button playlistPlay,playlistShuffle;
	private boolean playlistStarting;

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
		private int searchY;
	private int listTop;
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
        boolean nextParty=PartyClient.get().active(),nextPremium=spotify.hasPremium();
        if((partyWidgets&&!premiumWidgets)!=(nextParty&&!nextPremium)){
            request++;mode=Mode.SEARCH;results=savedSearch=libraryItems=List.of();searchText=status=filterText=openUri=openName=openImage="";
            preservedScroll=savedSearchScroll=savedLibraryScroll=0;refreshOnReopen=false;libraryLoading=false;playlistStarting=false;list=null;
        }
        partyWidgets=nextParty;
        premiumWidgets=nextPremium;
        if(partyWidgets&&!spotify.hasPremium()&&mode!=Mode.SEARCH){mode=Mode.SEARCH;results=List.of();searchText="";}
		if (list != null) preservedScroll = list.scrollAmount();
		layout=PlayerScreenLayout.of(width,height);
        left=layout.listX();right=left+layout.listW();
        searchY=PlayerScreenLayout.SEARCH_Y;listTop=PlayerScreenLayout.LIST_Y;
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

		playPauseButton = null;
		shuffleButton = null;
		playlistPlay=playlistShuffle=null;

		var roomsButton=addRenderableWidget(Button.builder(Component.literal("Salas de música"), b->PartyClient.get().open(this))
                .bounds(layout.roomsX(),4,layout.roomsW(),20).build());
        roomsButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Salas de música")));
        this.addRenderableWidget(Button.builder(Component.literal("Configurações"),
						b -> this.minecraft.setScreen(new SpotifySettingsScreen(this)))
				.bounds(layout.settingsX(),4,layout.settingsW(),20).build());
		this.addRenderableWidget(Button.builder(Component.literal("X").withStyle(ChatFormatting.RED), b -> onClose())
				.bounds(layout.closeX(),4,22,20).build());
		if (!connectedWidgets) {
			this.addRenderableWidget(Button.builder(Component.literal("Conectar ao Spotify"),
							b -> SpotifyModClient.connectFromUi())
					.bounds(this.width / 2 - 90, height / 2 - 10, 180, 20).build());
			return;
		}

		previousButton=transport("|<",0,spotify::previous);
        playPauseButton=transport(">",1,this::togglePlay);
        nextButton=transport(">|",2,spotify::next);
        shuffleButton=transport(shuffleLabel().getString(),3,this::toggleShuffle);
        addRenderableWidget(Button.builder(Component.literal("-"),b->spotify.adjustVolume(false))
                .bounds(layout.playerX(),layout.volumeY(),layout.volumeButtonW(),20).build());
        addRenderableWidget(Button.builder(Component.literal("+"),b->spotify.adjustVolume(true))
                .bounds(layout.playerX()+layout.playerW()-layout.volumeButtonW(),layout.volumeY(),layout.volumeButtonW(),20).build());
        this.addRenderableWidget(tab()).active=!(PartyClient.get().active()&&!spotify.hasPremium());

        if (mode == Mode.SEARCH) {
			searchBox = new EditBox(this.font, left, searchY, Math.max(1,right - left - 64), 20, Component.literal("Buscar"));
			searchBox.setMaxLength(200);
			searchBox.setHint(Component.literal(PartyClient.get().active()&&!spotify.hasPremium()?"Cole o link de uma faixa Spotify...":"Busque uma música, álbum ou playlist...").withStyle(ChatFormatting.DARK_GRAY));
			searchBox.setValue(searchText);
			searchBox.setResponder(s -> searchText = s);
			this.addRenderableWidget(searchBox);
			this.addRenderableWidget(Button.builder(Component.literal(PartyClient.get().active()&&!spotify.hasPremium()?"Enviar":"Buscar"), b -> doSearch())
					.bounds(right - 60, searchY, 60, 20).build());
		} else if (mode == Mode.PLAYLIST) {
			playlistPlay=addRenderableWidget(Button.builder(Component.literal(">"), b -> playOpenPlaylist(false))
					.bounds(layout.playlistPlayX(),PlayerScreenLayout.TOOLBAR_Y,24,20).build());
			playlistShuffle=addRenderableWidget(Button.builder(playlistShuffleLabel(), b -> playOpenPlaylist(!spotify.isShuffle()))
					.bounds(layout.playlistShuffleX(),PlayerScreenLayout.TOOLBAR_Y,layout.playlistShuffleW(),20).build());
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

		list = new ResultList(this.minecraft, layout.listW(), layout.listHeight(), listTop);
		list.updateSizeAndPosition(layout.listW(),layout.listHeight(),left,listTop);
		list.onPick = this::pick;
		list.glyph = mode == Mode.LIBRARY ? ">" : PartyClient.get().active()?"+":">";
		// Rows ask for their cover as they scroll into view; see Entry.renderContent.
		list.loadImage = spotify::loadImage;
		list.playback=spotify::state;
		list.setResults(results);
		list.setScrollAmount(preservedScroll);
		this.addRenderableWidget(list);
        if(refreshOnReopen) {
            refreshOnReopen=false;
            if(mode==Mode.LIBRARY)loadLibrary();
            else if(mode==Mode.PLAYLIST&&!openUri.isEmpty())loadPlaylistTracks(openUri);
        }
    }

    private Button transport(String text,int i,Runnable run){
        return addRenderableWidget(Button.builder(Component.literal(text),b->run.run())
                .bounds(layout.transportX(i),layout.controlsY(),layout.transportW(i),20).build());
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
		return Component.literal(spotify.isShuffle() ? "Shuffle ON" : "Shuffle");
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
		if(event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT&&connectedWidgets&&layout!=null&&
                (!PartyClient.get().active()||PartyClient.get().host())&&event.x()>=layout.playerX()&&event.x()<layout.playerX()+layout.playerW()&&
                event.y()>=layout.progressY()-4&&event.y()<layout.progressY()+8){
            spotify.seek((long)((event.x()-layout.playerX())/layout.playerW()*spotify.viewState().durationMs()));return true;
        }
        return super.mouseClicked(event,doubleClick);
	}

	private void doSearch() {
		String query = searchBox.getValue().trim();
		if (query.isEmpty()) return;
        switch(RoomSearchAccess.of(spotify.hasPremium(),PartyClient.get().active())){
            case LOCKED -> {status="Conecte uma conta Spotify Premium.";return;}
            case SUGGESTION -> {
                if(PartyClient.get().suggest(query)){searchBox.setValue("");status="Sugestão enviada ao Host.";}
                return;
            }
            case SPOTIFY -> {}
        }
		setFocused(null);
		searchBox.setFocused(false);
		preservedScroll = 0;
		status = "Buscando \"" + query + "\"...";
		results = List.of();
		if (list != null) list.setResults(results);
		int id = ++request;
		spotify.search(query, result -> {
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
		});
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
				.bounds(left,PlayerScreenLayout.TOOLBAR_Y,layout.tabW(),20).build();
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
		return Component.literal("Shuffle").withStyle(spotify.isShuffle()&&openUri.equals(spotify.playingPlaylist())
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
			graphics.drawString(this.font, Component.literal(trim(openName, Math.max(0,right-x))), x, searchY + 6, 0xFFFFFFFF);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		// Login/disconnect can finish while this screen is open.
		if (connectedWidgets != (spotify.playerMenusAllowed())||partyWidgets!=PartyClient.get().active()||premiumWidgets!=spotify.hasPremium()) rebuildWidgets();
		if (!connectedWidgets) {


			graphics.drawCenteredString(this.font,
					Component.literal("Conecte Spotify Premium para ouvir, ou entre em uma sala.").withStyle(ChatFormatting.GRAY),
					this.width / 2, height / 2 + 16, 0xFFA0A0A0);
			super.render(graphics, mouseX, mouseY, partialTick);
			return;
		}

		PlaybackState state = spotify.viewState();
        if(PartyClient.get().active())graphics.drawString(font,trim("Sala: "+PartyClient.get().room().name()+(spotify.hasPremium()?" · + fila":" · convidado"),Math.max(0,layout.roomsX()-left-4)),left,6,0xFF65D6A4);
		renderNowPlaying(graphics, state);
		boolean globalAllowed=!PartyClient.get().active()||PartyClient.get().host();
        if(previousButton!=null)previousButton.active=globalAllowed;
        if(nextButton!=null)nextButton.active=globalAllowed;
        if(playPauseButton!=null)playPauseButton.active=globalAllowed;
        if (playPauseButton != null) playPauseButton.setMessage(Component.literal(state.playing() ? "||" : ">"));
        if (shuffleButton != null){shuffleButton.active=spotify.hasPremium()&&!PartyClient.get().active();shuffleButton.setMessage(shuffleLabel());}
        if(playlistPlay!=null) {
			playlistPlay.active=!playlistStarting&&!PartyClient.get().active();playlistShuffle.active=!playlistStarting&&!PartyClient.get().active();
			playlistShuffle.setMessage(playlistShuffleLabel());
		}

		super.render(graphics, mouseX, mouseY, partialTick);

		renderContentHeader(graphics);
		if ((list == null || !list.hasResults()) && !status.isEmpty())
			graphics.drawCenteredString(this.font, Component.literal(status),
					(left+right)/2, listTop + 24, 0xFFA0A0A0);
	}

	private void renderNowPlaying(GuiGraphics graphics,PlaybackState state){
        String health=PartyClient.get().localGuest()?PartyClient.get().localAudioLabel():spotify.connectionStatus();
        playerRenderer.draw(new MiniPlayerPanel.Canvas(graphics,font),layout,state,spotify.lyrics(),spotify.viewPositionMs(),
                state.buffering()&&health.isBlank()?"Carregando...":health);
    }

    @Override
	public boolean isPauseScreen() {
		return false;
	}

	private static String trim(String text, int maxWidth) {
		return DisplayText.fit(text,maxWidth,Minecraft.getInstance().font::width);
	}

	/** Scrollable list of search results: thumbnail, title, subtitle. A click loads the URI. */
	private static final class ResultList extends ObjectSelectionList<ResultList.Entry> {
		/** What a row click does; the screen sets it, since a playlist opens while a track plays. */
		private Consumer<SearchItem> onPick;
		/** The affordance drawn on every row: "›" enters a library entry, "▶" plays it. */
		private String glyph = ">";
		/** Queues one cover download; called from a row the moment it becomes visible. */
		private Consumer<String> loadImage;
		private java.util.function.Supplier<PlaybackState> playback;

		private ResultList(Minecraft minecraft, int width, int height, int y) {
			super(minecraft, width, height, y, ROW_H);
		}

		@Override
		public int getRowWidth() {
			// Keep the rows clear of the scrollbar, drawn over the right edge of the list.
			return Math.max(1,getWidth() - 12);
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
