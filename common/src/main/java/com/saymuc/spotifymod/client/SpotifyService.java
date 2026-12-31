package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.report.ReportDiagnostics;
import com.saymuc.spotifymod.report.ReportPayload;
import com.google.gson.JsonObject;
import com.google.protobuf.ByteString;
import com.spotify.metadata.Metadata;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import xyz.gianlu.librespot.audio.MetadataWrapper;
import xyz.gianlu.librespot.audio.decoders.AudioQuality;
import xyz.gianlu.librespot.core.OAuth;
import xyz.gianlu.librespot.core.Session;
import xyz.gianlu.librespot.mercury.MercuryRequests;
import xyz.gianlu.librespot.metadata.PlayableId;
import xyz.gianlu.librespot.metadata.TrackId;
import java.util.concurrent.atomic.AtomicBoolean;
import xyz.gianlu.librespot.player.Player;
import xyz.gianlu.librespot.player.PlayerConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicLong;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Wraps librespot-java: logs in with the user's real Spotify account (Spotify Connect)
 * and plays audio through the local sound mixer.
 *
 * <p>Every librespot call is serialised on a single daemon thread ({@code spotify-worker}); the UI
 * never blocks the render thread. Callbacks from those calls run back on the render thread via
 * the client platform executor. Playback info is published as an immutable {@link PlaybackState}.
 */
public final class SpotifyService {
	/** Must match the redirect URI librespot's own {@code oauth()} uses for this client ID. */
	private static final String OAUTH_REDIRECT = "http://127.0.0.1:5588/login";

	private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "spotify-worker");
		t.setDaemon(true);
		return t;
	});

	/**
	 * Covers download on their own thread. A playlist queues dozens of them, and putting that queue
	 * on the playback worker would stall play/pause for seconds right after opening a playlist.
	 */
	private final ExecutorService currentCoverWorker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "spotify-now-playing-cover");
		t.setDaemon(true);
		return t;
	});

	private final ExecutorService imageWorker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "spotify-images");
		t.setDaemon(true);
		return t;
	});

	/**
	 * Search, library, playlist and lyric lookups: plain HTTP that can take seconds. Kept off
	 * {@link #worker} so a slow request never sits in front of a play/pause/seek command.
	 */
	private final ExecutorService http = Executors.newFixedThreadPool(2, r -> {
		Thread t = new Thread(r, "spotify-http");
		t.setDaemon(true);
		return t;
	});

	private final File stateDir;
	private final Supplier<PlayerPreferences> preferences;
	private final PreviousPress previousPress = new PreviousPress(); // playback worker only
	private final AtomicReference<PlaybackState> state = new AtomicReference<>(PlaybackState.EMPTY);
	/**
	 * A plain HTTP client. {@code session.client()} gzips every request body and adds
	 * {@code Content-Encoding: gzip}, which api-partner's pathfinder refuses with HTTP 415.
	 */
	private final OkHttpClient httpClient = new OkHttpClient.Builder()
        .callTimeout(12,java.util.concurrent.TimeUnit.SECONDS).build();
	private final SpotifyBrowser browser = new SpotifyBrowser();
	private final PlaylistCache playlistCache = new PlaylistCache();
	/** The URI whose cover is being fetched, render thread only. */
	private String pendingCover = "",lastCoverUri="",lastCoverUrl="";
	/** Synced lyrics of the current track; the worker writes it, the UI reads it. */
	private final AtomicReference<Lyrics> lyrics = new AtomicReference<>(Lyrics.NONE);
    @FunctionalInterface interface LyricsFetcher{Lyrics fetch(String uri,String artist,String title,long durationMs);}
    private volatile LyricsFetcher lyricFetcher=Lyrics::fetch;
    private volatile java.util.function.Function<String,byte[]> coverFetcher=this::downloadImage;
	/** Tracks in-flight lyric requests and bounded retries. */
    private final TrackCache<Lyrics> lyricCache=new TrackCache<>();
    private final ExecutorService lyricCurrent=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"spotify-lyrics-current");t.setDaemon(true);return t;});
    private final ExecutorService lyricAhead=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"spotify-lyrics-next");t.setDaemon(true);return t;});
    private final AtomicBoolean queueProbe=new AtomicBoolean(), recoveryProbe=new AtomicBoolean(), aheadBusy=new AtomicBoolean();
    private final PlaybackRecovery recovery=new PlaybackRecovery();
    private final TransportWatchdog transport=new TransportWatchdog();
    @FunctionalInterface interface StoredConnector { Session connect(File credentials) throws Exception; }
    private final StoredConnector storedConnector;
    private final java.util.function.LongSupplier transportClock;
    /** Kept across failed replacement logins, not across worlds or an explicit reconnect. */
    private record ReconnectPlayback(PlaybackState state,boolean resume,boolean shuffle,PlaylistWindow window,String playlist) {
        ReconnectPlayback paused(){return new ReconnectPlayback(state,false,shuffle,window,playlist);}
    }
    private final AtomicReference<ReconnectPlayback> reconnectPlayback=new AtomicReference<>();
    private final ConnectionFeedback connectionFeedback=new ConnectionFeedback();
    private volatile long lastQueueProbe;
    private volatile PlaylistWindow playlistWindow;
    private volatile String intendedUri="",lastEndedUri="";
    private volatile long lastEndedAt;
    private volatile PlaybackRecovery.Retry restorePosition;
    private volatile boolean userPaused;
    private volatile String connectionStatus="";
    String connectionStatus(){return connectionStatus;}
    ConnectionFeedback.Event pollConnectionNotice(){return connectionFeedback.poll(worldGeneration.get(),System.nanoTime());}
    private void connectionNotice(long generation,ConnectionFeedback.Event event){
        connectionFeedback.publish(generation,event,System.nanoTime());
    }

	private final PlaybackLoadGate loadGate = new PlaybackLoadGate();
	private volatile Session session;
	private volatile Player player;
	private volatile String displayName;
	private volatile boolean shuffle;
	private final AtomicLong worldGeneration = new AtomicLong();
	private final AtomicLong playlistRequest = new AtomicLong();
    private final AtomicLong partyGeneration=new AtomicLong();
	// Only report a playlist as started when librespot confirms its first track.
	private record PlaylistStart(Player player,String uri,Consumer<Exception> callback,long started,long generation,long request) {}
	private final AtomicReference<PlaylistStart> pendingPlaylist=new AtomicReference<>();
	private volatile String playingPlaylist="";

	String playingPlaylist() { return playingPlaylist; }

	/** Image URLs whose bytes are already being fetched, render thread only. */
	private static final int MAX_PENDING_IMAGES = 64;
	private final Set<String> pendingImages = new HashSet<>();

	public SpotifyService(File stateDir) {
		this(stateDir, () -> PlayerPreferences.DEFAULT);
	}

	SpotifyService(File stateDir, Supplier<PlayerPreferences> preferences) {
        this(stateDir,preferences,null,System::nanoTime);
    }

    SpotifyService(File stateDir,Supplier<PlayerPreferences> preferences,StoredConnector connector,java.util.function.LongSupplier clock) {
		this.stateDir = stateDir;
        this.storedConnector=connector==null?credentials->newBuilder(credentials).stored(credentials).create():connector;
        this.transportClock=clock;
		this.preferences = preferences;
		// librespot writes credentials.json/cache here; the game won't create the folder for us.
		if (!stateDir.exists() && !stateDir.mkdirs())
			CoreLog.LOGGER.warn("Could not create Spotify state directory: {}", stateDir);
	}

	/** The latest playback snapshot, safe to read from the render thread. */
	public PlaybackState state() {
		return state.get();
	}

	public boolean isConnected() {
        return player != null;
    }
    /** Product info is supplied by Spotify; a successfully authenticated session alone
     * does not establish a Premium entitlement. Unknown product fails closed. */
    boolean hasPremium(){
        Session current=session;
        return player!=null&&current!=null&&"premium".equalsIgnoreCase(current.getUserAttribute("type",""));
    }
    String reportPremium(){
        Session current=session;
        if(current==null)return "UNKNOWN";
        try{
            String type=current.getUserAttribute("type","");
            return "premium".equalsIgnoreCase(type)?"PREMIUM":"free".equalsIgnoreCase(type)?"NON_PREMIUM":"UNKNOWN";
        }catch(RuntimeException ex){return "UNKNOWN";}
    }
    boolean playerMenusAllowed(){return hasPremium()||PartyClient.get().active()||!state().uri().isEmpty()&&session==null;}
    PlaybackState viewState(){return PartyClient.get().guestState(state());}


	/** The account's display name, or {@code null} before a successful login. */
	public String displayName() {
		return displayName;
	}

	/**
	 * Refreshes the playback position from the player's local clock. Called every client tick: it is
	 * a cheap local read, not a librespot call, so it stays off the worker.
	 *
	 * <p>librespot only moves its clock when it decodes an audio buffer, so raw reads arrive in
	 * bursts: driving anything straight from them makes the lyrics and the bar step. The playhead
	 * published here advances at real time between reads and eases toward the reported value, which
	 * slides instead of jumping. A jump of more than 1.5s (a seek, a new track) is followed exactly.
	 */
	public void tick() {
		long now=System.nanoTime();
        playlistCache.expire(now);lyricCache.expire(now);
        if(recovery.stalled(now)){
            connectionStatus="Carregamento demorado — verifique a conexão";
            CoreLog.LOGGER.warn("Spotify load exceeded 45s: uri={}, reconnecting={}",state.get().uri(),recovery.disconnected());
            if(!userPaused)recovery.failed(intendedUri,state.get().positionMs(),now);
            if(recovery.exhausted()){
                connectionStatus="Falha na reprodução — reconecte";
                reportPlaybackFailure(new java.net.SocketTimeoutException("Playback recovery exhausted"));
            }
        }
        pollTransport(transportClock.getAsLong());pollRecovery(now);
        if(PartyClient.get().active())probeRoomNext(now);
        else if(transport.ready(transportClock.getAsLong()))probeNext(now);
		var pending=pendingPlaylist.get();
		if(pending!=null&&System.nanoTime()-pending.started()>45_000_000_000L)
			completePlaylist(pending,new IllegalStateException("Spotify não confirmou a reprodução da playlist."));
		Player p = player;
		if (p == null) return;
		int reported;
		try { reported = p.time(); }
		catch (RuntimeException ex) {
			if (p == player) CoreLog.LOGGER.debug("Spotify clock unavailable", ex);
			return;
		}
		if (p != player) return;
		if (reported >= 0) {
			PlaybackState snapshot = state.get();
			boolean advancing = snapshot.playing() && !snapshot.buffering();
			// The state itself is shared with the worker, so the filter lives beside it.
			synchronized (playhead) {
				long position = playhead.update(reported, advancing, System.nanoTime());
				state.updateAndGet(s -> s.withPosition(position));
			}
		}
	}

	/** The position the UI shows, which is smoother than what librespot reports. */
	private final Playhead playhead = new Playhead();

	/**
	 * The position to draw at this very frame. {@link #tick()} only refreshes it once per client
	 * tick, so this fills in the time since then; the lyrics and the progress bar animate off it so
	 * they glide every frame instead of stepping at the tick rate.
	 */
	public long framePositionMs() {
		synchronized (playhead) {
			long position = playhead.sample(System.nanoTime());
			long duration = state.get().durationMs();
			return duration > 0 ? Math.min(position, duration) : position;
		}
	}

    /** All room guests render progress/lyrics from the shared, interpolated timeline. */
    long viewPositionMs(){return PartyClient.get().localGuest()?PartyClient.get().position():framePositionMs();}

	private void anchorPlayhead(long positionMs) {
		synchronized (playhead) {
			playhead.anchor(positionMs, System.nanoTime());
		}
	}

	/**
	 * Only called when a visible player needs an image. Uses a separate worker so a slow
	 * Spotify CDN request/JPEG decode never blocks volume or track shortcuts.
	 * One current-cover request can be in flight; a newer track is picked up after completion.
	 */
	void ensureCover() {
		PlaybackState snapshot = viewState();
		String uri = snapshot.uri(), cover = RoomPlaybackView.coverUrl(snapshot.coverId());
        // A late valid metadata event should bypass only a negative cache entry, not evict
        // an already rendered texture or cause a duplicate in-flight download.
        if(uri.equals(lastCoverUri)&&!cover.isEmpty()&&!cover.equals(lastCoverUrl))ClientPlatform.get().retryCover(uri);
        lastCoverUri=uri;lastCoverUrl=cover;
        Session active=session;
        boolean canResolve=active!=null&&uri.startsWith("spotify:track:");
        if (uri.isEmpty() || (cover.isEmpty()&&!canResolve) || ClientPlatform.get().hasCover(uri) || !pendingCover.isEmpty()) return;
		pendingCover = uri;
        long generation=worldGeneration.get();
		currentCoverWorker.execute(() -> {
			byte[] result = CoverImages.fetchWithFallback(cover, () -> {
                if(!canResolve||generation!=worldGeneration.get()||active!=session||active.reconnecting())return "";
                try{
                    return RoomPlaybackView.coverUrl(browser.trackArtwork(active,uri,cover));
                }catch(Exception ex){CoreLog.LOGGER.debug("Spotify artwork metadata unavailable",ex);return "";}
            },coverFetcher);
			ClientPlatform.get().execute(() -> {
				try {
                    if(generation!=worldGeneration.get())return;
					PlaybackState current = viewState();
					if (uri.equals(current.uri()) && cover.equals(RoomPlaybackView.coverUrl(current.coverId()))) ClientPlatform.get().putCover(uri, result);
				} finally {
					pendingCover = "";
				}
			});
		});
	}

	private byte[] downloadImage(String url) {
		try (Response response = httpClient.newCall(new Request.Builder().url(url).build()).execute()) {
			ResponseBody body = response.body();
			if (!response.isSuccessful() || body == null || body.contentLength() > CoverImages.MAX_COVER_BYTES) return null;
			return CoverImages.toPng(CoverImages.readBounded(body.byteStream(), CoverImages.MAX_COVER_BYTES));
		} catch (Exception ex) {
			CoreLog.LOGGER.warn("Could not fetch Spotify artwork", ex);
			return null;
		}
	}

    /** Current lyrics use a dedicated worker, independent of browsing and next-track prefetch. */
    public void ensureLyrics() {
        var snapshot=viewState();String uri=snapshot.uri();
        if(uri.isEmpty()){lyrics.set(Lyrics.NONE);return;}
        var hit=lyricCache.get(uri,System.nanoTime());
        if(hit!=null){lyrics.set(hit);return;}
        if(snapshot.title().isEmpty()||snapshot.artist().isEmpty())return;
        if(!lyrics.get().uri().equals(uri))lyrics.set(Lyrics.NONE.withUri(uri));
        var ticket=lyricCache.begin(uri,System.nanoTime());
        if(ticket==null)return;
        lyrics.set(Lyrics.NONE.withUri(uri));
        lyricCurrent.execute(()->fetchLyrics(ticket,snapshot.artist(),snapshot.title(),snapshot.durationMs()));
    }
    private void fetchLyrics(TrackCache.Ticket ticket,String artist,String title,long duration){
        try{
            Lyrics result=lyricFetcher.fetch(ticket.uri(),artist,title,duration);
            if(result==null||!ticket.uri().equals(result.uri()))throw new IllegalStateException("Lyrics response mismatch");
            finishLyrics(ticket,result);
        }catch(RuntimeException ex){finishLyrics(ticket,new Lyrics(ticket.uri(),false,List.of(),true));}
    }
    private void finishLyrics(TrackCache.Ticket ticket,Lyrics value) {
        // Workers populate only the cache. The client thread picks the current view's
        // URI; no asynchronous reply from another track/room can replace displayed lyrics.
        lyricCache.complete(ticket,value,value.failed(),System.nanoTime());
    }
    private void probeRoomNext(long now){
        var room=PartyClient.get().room();
        if(room==null||room.queue().isEmpty()||!preferences.get().lyricsEnabled()||now-lastQueueProbe<3_000_000_000L||!aheadBusy.compareAndSet(false,true))return;
        lastQueueProbe=now;
        var next=room.queue().get(0).track();
        if((room.current()!=null&&next.uri().equals(room.current().track().uri()))||next.title().isBlank()||next.artist().isBlank()){aheadBusy.set(false);return;}
        var ticket=lyricCache.begin(next.uri(),now);
        if(ticket==null){aheadBusy.set(false);return;}
        lyricAhead.execute(()->{
            try{fetchLyrics(ticket,next.artist(),next.title(),next.durationMs());}
            finally{aheadBusy.set(false);}
        });
    }
    private void probeNext(long now) {
        var p=player;var active=session;
        if(p==null||active==null||recovery.disconnected()||!preferences.get().lyricsEnabled()||now-lastQueueProbe<3_000_000_000L||!queueProbe.compareAndSet(false,true))return;
        lastQueueProbe=now;
        worker.execute(()->{
            try {
                if(p!=player||active!=session||!p.isReady()||recovery.disconnected())return;
                // Read the actual native queue, including user-added and shuffled tracks.
                var next=p.tracks(true).next;
                if(next.isEmpty())return;
                PlayableId id=null;
                for(var candidate:next){
                    try{var playable=PlayableId.from(candidate);if(playable!=null&&playable.toSpotifyUri().startsWith("spotify:track:")){id=playable;break;}}
                    catch(RuntimeException ignored){/* Delimiters or unavailable tracks are not lyrics candidates. */}
                }
                if(id==null)return;
                String uri=id.toSpotifyUri();
                if(!uri.startsWith("spotify:track:")||uri.equals(state.get().uri()))return;
                if(!aheadBusy.compareAndSet(false,true))return;
                var ticket=lyricCache.begin(uri,System.nanoTime());if(ticket==null){aheadBusy.set(false);return;}
                lyricAhead.execute(()->{
                    try {
                        if(active!=session||recovery.disconnected()){lyricCache.cancel(ticket);return;}
                        var meta=active.api().getMetadata4Track(TrackId.fromUri(uri));
                        if(active!=session){lyricCache.cancel(ticket);return;}
                        fetchLyrics(ticket,artists(meta),meta.getName(),meta.getDuration());
                    } catch(Exception ex){
                        CoreLog.LOGGER.debug("Could not prefetch next lyrics for {}",uri,ex);
                        finishLyrics(ticket,new Lyrics(uri,false,List.of(),true));
                    }finally{aheadBusy.set(false);}
                });
            } catch(RuntimeException ex){CoreLog.LOGGER.debug("Spotify queue unavailable",ex);}
            finally{queueProbe.set(false);}
        });
    }
    private ReconnectPlayback captureReconnectPlayback(){
        PlaybackState before=state.get();
        // A track ending normally must not be restarted after a session replacement.
        boolean ended=before.durationMs()>0&&before.positionMs()>=Math.max(0,before.durationMs()-1000);
        return new ReconnectPlayback(before,!userPaused&&!ended&&(before.playing()||before.buffering())
                &&before.uri().startsWith("spotify:track:"),shuffle,playlistWindow,playingPlaylist);
    }
    private void cancelReconnectPlayback(){
        reconnectPlayback.updateAndGet(saved->saved==null?null:saved.paused());
    }
    private void resetTransport(){
        synchronized(transport){transport.reset();reconnectPlayback.set(null);}
    }

    private void pollTransport(long now){
        var attempt=transport.claim(now);
        if(attempt==null)return;
        long generation=worldGeneration.get();
        worker.execute(()->{
            synchronized(transport){
                if(generation!=worldGeneration.get()||!transport.begin(attempt))return;
                if(player!=null&&reconnectPlayback.get()==null)reconnectPlayback.set(captureReconnectPlayback());
            }
            try{
                CoreLog.LOGGER.warn("Spotify stored-session recovery attempt {}/4",attempt.number());
                // After the native grace period, close the old player/socket before creating a replacement.
                if(session!=null||player!=null)closeConnection();
                if(generation!=worldGeneration.get()||!transport.current(attempt))return;
                // A failed prior attempt deliberately left recovery marked disconnected. New
                // login has its own native callbacks and must not inherit that old flag.
                recovery.reset();
                loginStoredBlocking(generation);
                ReconnectPlayback saved;
                synchronized(transport){
                    if(generation!=worldGeneration.get()||!transport.current(attempt))return;
                    if(player==null||recovery.disconnected())throw new IOException("Spotify session not established");
                    if(!transport.succeeded(attempt,transportClock.getAsLong()))return;
                    recovery.established(System.nanoTime());
                    connectionStatus="";
                    saved=reconnectPlayback.getAndSet(null);
                }
                if(generation!=worldGeneration.get())return;
                if(saved!=null){
                    try{
                        applyVolume(player,saved.state().volume());
                        player.setShuffle(saved.shuffle());shuffle=saved.shuffle();
                    }catch(RuntimeException ex){CoreLog.LOGGER.debug("Could not restore Spotify volume/shuffle",ex);}
                    if(saved.resume()&&!userPaused&&!PartyClient.get().active()){
                        var before=saved.state();
                        if(saved.window()!=null&&saved.window().active()&&saved.window().current().equals(before.uri())){
                            playlistWindow=saved.window();playingPlaylist=saved.playlist();
                        }
                        intendedUri=before.uri();recovery.failed(before.uri(),before.positionMs(),System.nanoTime());
                        connectionStatus="Aguardando retomada...";
                    }
                }
                connectionNotice(generation,ConnectionFeedback.Event.RESTORED);
            }catch(Exception ex){
                if(generation!=worldGeneration.get()||!transport.current(attempt))return;
                if(session!=null||player!=null)closeConnection();
                synchronized(transport){
                    if(generation!=worldGeneration.get()||!transport.current(attempt))return;
                    boolean retry=transport.failed(attempt,transportClock.getAsLong(),StoredLoginFailures.retryable(ex));
                    recovery.dropped();
                    connectionStatus=retry?"Conexão instável — tentando novamente":"Reconexão não concluída — use Reconectar";
                    if(!retry){
                        reconnectPlayback.set(null);
                        connectionNotice(generation,ConnectionFeedback.Event.FAILED);
                    }
                    // Log the exception type, not credential bodies or authorization data.
                    if(!retry)ReportDiagnostics.record(ReportPayload.Event.CONNECTION,ex.getCause() instanceof LinkageError?ex.getCause():ex);
                    CoreLog.LOGGER.warn("Spotify stored-session recovery attempt {} failed ({}); retry={}",
                            attempt.number(),ex.getClass().getSimpleName(),retry);
                }
            }
        });
    }
    private void reportPlaybackFailure(Throwable error){
        if(recovery.exhausted()&&!userPaused)ReportDiagnostics.record(ReportPayload.Event.PLAYBACK,error);
        else ReportDiagnostics.recordQuiet(ReportPayload.Event.PLAYBACK,error);
    }
    private void pollRecovery(long now) {
        if(PartyClient.get().active()||player==null||session==null||userPaused||recovery.disconnected()||!recoveryProbe.compareAndSet(false,true))return;
        var retry=recovery.poll(now);
        if(retry==null){recoveryProbe.set(false);return;}
        var p=player;var active=session;long generation=worldGeneration.get();
        worker.execute(()->{
            try {
                if(p!=player||active!=session||generation!=worldGeneration.get()||userPaused||!retry.uri().equals(intendedUri))return;
                if(transportDown()||active.reconnecting()||!p.isReady()){
                    recovery.defer(retry,System.nanoTime());return;
                }
                CoreLog.LOGGER.info("Recovering Spotify playback: mode={}, track={}",retry.advance()?"advance":"reload",retry.uri());
                connectionStatus="Recuperando reprodução...";
                recovery.loading(System.nanoTime());loadGate.end();loadGate.markLoading(System.nanoTime());
                if(retry.advance())p.next();
                else{
                    restorePosition=retry;
                    p.load(retry.uri(),true,false);
                    var w=playlistWindow;if(w!=null&&w.active()&&w.current().equals(retry.uri()))w.reload(p::addToQueue);
                    // Native decoder may not be ready to seek here; restart the failed track safely.
                }
            } catch(RuntimeException ex){
                loadGate.end();recovery.failed(retry.uri(),retry.position(),System.nanoTime());
                reportPlaybackFailure(ex);
                connectionStatus=recovery.exhausted()?"Falha na reprodução — reconecte":"Falha de áudio — aguardando recuperação";
                CoreLog.LOGGER.warn("Spotify recovery attempt failed",ex);
            }
            finally{recoveryProbe.set(false);}
        });
    }

	/** The lyrics of the current track (or of the previous one, briefly). Render thread only. */
	public Lyrics lyrics() {
        String uri=viewState().uri();
        if(uri.isEmpty())return Lyrics.NONE;
        Lyrics displayed=lyrics.get();
        return uri.equals(displayed.uri())?displayed:Lyrics.NONE.withUri(uri);
	}

	/**
	 * Logs in, reusing stored credentials if present. On a fresh login the caller's
	 * {@code onAuthUrl} is invoked with the authorization URL that the user must open, so the UI
	 * can show it (librespot only logs it to the console, which a shipped mod doesn't have).
	 * {@code onComplete} is called back on the render thread with {@code null} on success.
	 */
	public void login(Consumer<String> onAuthUrl, Consumer<Exception> onComplete) {
		submit(() -> {
            if(session==null){resetTransport();recovery.reset();}
			loginBlocking(onAuthUrl);
			return null;
		}, onComplete);
	}

	/** Applies changed device and quality settings, preserving stored credentials. */
	public void reconnect(Consumer<String> onAuthUrl, Consumer<Exception> onComplete) {
		submit(() -> {
            resetTransport();
			closeConnection();
			loginBlocking(onAuthUrl);
			return null;
		}, onComplete);
	}

	/** Connects using credentials from a previous login. {@code onComplete} runs on the render thread. */
    public void loginStored(Consumer<Exception> onComplete) {
        long generation=worldGeneration.get();
        if(!credentialsFile().isFile()){if(onComplete!=null)onComplete.accept(null);return;}
        connectionNotice(generation,ConnectionFeedback.Event.CONNECTING);
        connectionStatus="Conectando ao Spotify...";
        ReportDiagnostics.recordAttempt(ReportPayload.Event.LOGIN);
        submit(()->{
            try{
                loginStoredBlocking(generation);
                synchronized(transport){
                    if(generation!=worldGeneration.get())return null;
                    if(player==null||recovery.disconnected())throw new IOException("Spotify session not established");
                    transport.established(transportClock.getAsLong());
                    connectionStatus="";
                    connectionNotice(generation,ConnectionFeedback.Event.CONNECTED);
                }
            }catch(Exception ex){
                if(generation!=worldGeneration.get())return null;
                if(session!=null||player!=null)closeConnection();
                synchronized(transport){
                    if(generation!=worldGeneration.get())return null;
                    if(!StoredLoginFailures.retryable(ex))throw ex;
                    ReportDiagnostics.recordQuiet(ReportPayload.Event.LOGIN,ex);
                    transport.initialFailure(transportClock.getAsLong());recovery.dropped();
                    connectionStatus="Conexão instável — tentando novamente";
                    connectionNotice(generation,ConnectionFeedback.Event.RECONNECTING);
                    CoreLog.LOGGER.warn("Spotify auto-connect failed ({}); retry scheduled",ex.getClass().getSimpleName());
                }
            }
            return null;
        },error->{
            if(error!=null){
                ReportDiagnostics.record(ReportPayload.Event.LOGIN,error.getCause() instanceof LinkageError?error.getCause():error);
                connectionStatus="Falha ao conectar — use Reconectar";
                CoreLog.LOGGER.warn("Spotify initial login failed ({})",error.getCause() instanceof LinkageError?error.getCause().getClass().getSimpleName():error.getClass().getSimpleName());
                connectionNotice(generation,ConnectionFeedback.Event.FAILED);
            }
            if(onComplete!=null)onComplete.accept(error);
        });
    }

	public void play(String input, Consumer<Exception> onComplete) {
        if(PartyClient.get().active()){
            try{PartyClient.get().add(new SearchItem(toUri(input),input,"",""));}catch(IllegalArgumentException e){if(onComplete!=null)onComplete.accept(e);}return;
        }
		playlistRequest.incrementAndGet();
		submit(() -> {
			Player p = readyPlayer();
			String uri = toUri(input);
			previousPress.reset();
			// Never wait on the playback worker or overlap a stuck librespot load.
			switch (loadGate.tryBegin(System.nanoTime())) {
				case BUSY -> throw new IllegalStateException("A reprodução anterior ainda está carregando. Tente novamente.");
				case STALLED -> {
                    resetTransport();closeConnection();
					throw new IllegalStateException("Carregamento travado. Spotify desconectado; conecte novamente.");
				}
				case STARTED -> { }
			}
            playingPlaylist="";playlistWindow=null;
            var previous=pendingPlaylist.get();if(previous!=null)completePlaylist(previous,new IllegalStateException("Reprodução substituída."));
			restorePosition=null;intendedUri=uri;userPaused=false;recovery.cancel();connectionStatus="";
			// Keep the user's shuffle choice when starting something new.
			try {
				recovery.loading(System.nanoTime());
                p.load(uri, true, shuffle);
			} catch (RuntimeException ex) {
				loadGate.end();recovery.failed(uri,0,System.nanoTime());
				throw ex;
			}
			return null;
		}, onComplete);
	}

	/** Fetch every page (without depending on artwork/metadata), then explicitly queue the tracks.
	 * The native playlist resolver can swallow a failed context load and return normally. */
	void playPlaylist(String input,boolean random,Consumer<Exception> onComplete) {
        if(PartyClient.get().active()){if(onComplete!=null)onComplete.accept(new IllegalStateException("Escolha faixas individuais na sala."));return;}
		long request=playlistRequest.incrementAndGet(),generation=worldGeneration.get();
		Session active=session;
		http.execute(()->{
			try {
				String uri=toUri(input);
				if(!uri.startsWith("spotify:playlist:")||active==null)throw new IllegalStateException("Playlist ou sessão indisponível.");
                if(recovery.disconnected()||active.reconnecting())throw new IllegalStateException("Spotify reconectando. Tente novamente quando a conexão voltar.");
				var result=browser.playlistUris(active,uri);
				if(result.status()!=LookupResult.Status.SUCCESS)throw new IllegalStateException("Não foi possível carregar a playlist completa. Tente novamente.");
				var ordered=PlaylistPlayback.plan(result.items(),random,new Random());
				if(request!=playlistRequest.get()||generation!=worldGeneration.get()||session!=active)return;
				submit(()->{
					if(request!=playlistRequest.get()||session!=active)return null;
					Player p=readyPlayer();
					var decision=loadGate.tryBegin(System.nanoTime());
                    if(decision==PlaybackLoadGate.Decision.STALLED){resetTransport();closeConnection();throw new IllegalStateException("Carregamento travado. Reconecte o Spotify.");}
                    if(decision!=PlaybackLoadGate.Decision.STARTED)throw new IllegalStateException("Aguarde a reprodução anterior carregar.");
					previousPress.reset();
					playingPlaylist="";
					var start=new PlaylistStart(p,ordered.get(0),onComplete,System.nanoTime(),generation,request);
					var old=pendingPlaylist.getAndSet(start);
					if(old!=null)notifyPlaylist(old,new IllegalStateException("Reprodução substituída."));
					try {
						playingPlaylist=uri;
                        var window=new PlaylistWindow(ordered);playlistWindow=window;
                        String first=window.current();intendedUri=first;userPaused=false;recovery.cancel();recovery.loading(System.nanoTime());
                        p.load(first,true,false);
                        var actual=p.currentPlayable();
                        if(actual==null||!first.equals(actual.toSpotifyUri()))throw new IllegalStateException("Spotify não aceitou a primeira faixa.");
                        window.appendNext(p::addToQueue);
						shuffle=random;
					} catch(RuntimeException ex) {
						loadGate.end();completePlaylist(start,ex);
					}
					return null;
				},ex->{if(ex!=null&&request==playlistRequest.get()&&generation==worldGeneration.get()) {
					// A pending operation handles its own failure; readiness failures have no pending start.
					onComplete.accept(ex);
				}});
			} catch(Exception ex) {
				ClientPlatform.get().execute(()->{
					if(request==playlistRequest.get()&&generation==worldGeneration.get())onComplete.accept(ex);
				});
			}
		});
	}
	private void notifyPlaylist(PlaylistStart start,Exception error) {
		ClientPlatform.get().execute(()->{
			if(start.generation()==worldGeneration.get()&&start.request()==playlistRequest.get()&&start.callback()!=null)start.callback().accept(error);
		});
	}
	private void completePlaylist(PlaylistStart start,Exception error) {
		if(pendingPlaylist.compareAndSet(start,null)) {
			if(error!=null)playingPlaylist="";
			notifyPlaylist(start,error);
		}
	}
	private void failPendingPlaylist(Player p,Exception error) {
		var pending=pendingPlaylist.get();if(pending!=null&&pending.player()==p)completePlaylist(pending,error);
	}

	/** Search failures and partial results are distinct from a successful empty response. */
	public void search(String query, Consumer<LookupResult<SearchItem>> onResult) {
		submitLookup(null, active -> browser.search(active, query), onResult);
	}

	@FunctionalInterface
	private interface Lookup {
		LookupResult<SearchItem> run(Session active) throws Exception;
	}

	private void submitLookup(String cacheKey, Lookup lookup, Consumer<LookupResult<SearchItem>> onResult) {
        Session active = session;
        long generation=worldGeneration.get(), epoch=playlistCache.epoch();
        if(cacheKey!=null&&active!=null) {
            var cached=playlistCache.get(cacheKey,System.nanoTime());
            if(cached!=null&&active==session&&generation==worldGeneration.get()&&epoch==playlistCache.epoch()) {
                onResult.accept(cached);
                return;
            }
        }
		http.execute(() -> {
			LookupResult<SearchItem> result;
			try {
				result = active == null || active != session || generation!=worldGeneration.get() || recovery.disconnected() || active.reconnecting()
						? LookupResult.failure() : lookup.run(active);
			} catch (Exception ex) {
				if(generation==worldGeneration.get()&&active==session)ReportDiagnostics.recordQuiet(ReportPayload.Event.LOOKUP,ex);
                CoreLog.LOGGER.warn("Spotify lookup failed", ex);
				result = LookupResult.failure();
			}
			LookupResult<SearchItem> answer = result;
			ClientPlatform.get().execute(() -> {
                if(generation!=worldGeneration.get())return;
                if(active!=session||epoch!=playlistCache.epoch()) {onResult.accept(LookupResult.failure());return;}
                if(cacheKey!=null)playlistCache.put(cacheKey,answer,System.nanoTime(),epoch);
                onResult.accept(answer);
            });
		});
	}

	/**
	 * The user's playlists, delivered on the render thread. The list comes from the account's
	 * rootlist — what Spotify's own "Sua biblioteca" shows — not from the user profile: the profile
	 * only carries the public playlists, so anyone with private ones saw just a few of them.
	 *
	 * <p>The rootlist holds nothing but URIs, so every playlist is then read for its name and cover.
	 * A playlist that fails keeps a retryable placeholder instead of disappearing, and one with no cover
	 * of its own falls back to its first track's album art, so no row is left blank.
	 */
	public void library(Consumer<LookupResult<SearchItem>> onResult) {
		submitLookup("library",browser::library, onResult);
	}


	/**
	 * A playlist's tracks, delivered on the render thread. The playlist itself comes back as proto
	 * carrying item URIs, so names, artists and covers are fetched in bounded
	 * extended-metadata batches. Anything that is not a track (an episode, a local
	 * file) is skipped, and the playlist's own order is kept, duplicate tracks included.
	 */
	public void playlistTracks(String playlistUri, Consumer<LookupResult<SearchItem>> onResult) {
		submitLookup("tracks:"+playlistUri,active -> browser.playlistTracks(active, playlistUri), onResult);
	}


	/**
	 * Downloads an image (public Spotify CDN URL) on the worker and registers it as a texture,
	 * keyed by the URL so the list can look it up while rendering.
	 */
	public void loadImage(String url) {
		if (url == null || url.isBlank() || ClientPlatform.get().hasCover(url) || pendingImages.size() >= MAX_PENDING_IMAGES || !pendingImages.add(url)) return;
        long generation=worldGeneration.get();
		imageWorker.execute(() -> {
			byte[] result = generation==worldGeneration.get()?CoverImages.fetchWithFallback(url,()->"",coverFetcher):null;
			ClientPlatform.get().execute(() -> {
				try {
					if(generation==worldGeneration.get())ClientPlatform.get().putCover(url, result);
				} finally {
					pendingImages.remove(url);
				}
			});
		});
	}

    boolean transportDown(){return recovery.disconnected()||!transport.ready(transportClock.getAsLong());}
    void partyStop(){
        partyGeneration.incrementAndGet();playlistRequest.incrementAndGet();
        submit(()->{playlistWindow=null;playingPlaylist="";pendingPlaylist.set(null);userPaused=true;cancelReconnectPlayback();recovery.cancel();
            Player p=player;if(p!=null)p.pause();return null;},null);
    }
    void partyLoad(String uri,Consumer<Exception> result){
        long token=partyGeneration.get();playlistRequest.incrementAndGet();
        submit(()->{
            if(token!=partyGeneration.get())return null;
            Player p=readyPlayer();playlistWindow=null;playingPlaylist="";pendingPlaylist.set(null);
            restorePosition=null;recovery.cancel();loadGate.end();loadGate.markLoading(System.nanoTime());
            intendedUri=uri;userPaused=false;p.setShuffle(false);
            try{p.load(uri,true,false);}catch(RuntimeException ex){loadGate.end();throw ex;}return null;
        },result);
    }
    void partyAlign(String uri,long position,boolean playing,boolean seek){
        long token=partyGeneration.get();
        submit(()->{if(token!=partyGeneration.get())return null;Player p=readyPlayer();PlaybackState s=state.get();
            if(!uri.equals(s.uri())||s.buffering())return null;
            if(seek)p.seek((int)Math.min(Integer.MAX_VALUE,position));
            if(playing!=s.playing()){if(playing)p.play();else p.pause();}return null;},null);
    }
    void resolvePartyTrack(SearchItem item,Consumer<com.saymuc.spotifymod.party.RoomProtocol.Track> result){
        long generation=worldGeneration.get();Session current=session;
        if(item.durationMs()>0){result.accept(new com.saymuc.spotifymod.party.RoomProtocol.Track(item.uri(),item.title(),item.subtitle(),item.imageUrl(),item.durationMs()));return;}
        if(current==null){result.accept(null);return;}
        http.execute(()->{
            com.saymuc.spotifymod.party.RoomProtocol.Track track=null;
            try{var meta=browser.trackMetadata(current,item.uri());
                if(meta!=null)track=new com.saymuc.spotifymod.party.RoomProtocol.Track(item.uri(),meta.title(),meta.subtitle(),meta.imageUrl(),meta.durationMs());}
            catch(Exception ex){CoreLog.LOGGER.debug("Room track metadata unavailable",ex);}
            var resolved=track;ClientPlatform.get().execute(()->{if(generation==worldGeneration.get()&&current==session)result.accept(resolved);});
        });
    }

	public void pause() {
        if(PartyClient.get().controls(com.saymuc.spotifymod.party.RoomProtocol.Action.PAUSE,0))return;
		submit(() -> {
			Player p = player;
			userPaused=true;cancelReconnectPlayback();recovery.cancel();if (p != null) p.pause();
			return null;
		}, null);
	}

	public void resume() {
        if(PartyClient.get().controls(com.saymuc.spotifymod.party.RoomProtocol.Action.RESUME,0))return;
		submit(() -> {
			Player p = player;
			userPaused=false;if (hasPremium()&&p != null&&!recovery.disconnected()) p.play();
			return null;
		}, null);
	}

	public void next() {
        if(PartyClient.get().controls(com.saymuc.spotifymod.party.RoomProtocol.Action.NEXT,0))return;
		submit(() -> {
			Player p = player;
			previousPress.reset();
			if (canControlTrack(p)) {userPaused=false;recovery.cancel();p.next();}
			return null;
		}, null);
	}

	public void previous() {
        if(PartyClient.get().controls(com.saymuc.spotifymod.party.RoomProtocol.Action.PREVIOUS,0))return;
		long pressedAt = System.nanoTime();
		submit(() -> {
			Player p = player;
			if (canControlTrack(p)) {
				if (previousPress.press(state.get().uri(), pressedAt) == PreviousPress.Action.PREVIOUS) {
					// librespot itself restarts instead of skipping back when position >= 3s.
					// Re-anchor even if this second command sat in the worker queue.
					p.seek(0);
					p.previous();
				} else p.seek(0);
			} else previousPress.reset();
			return null;
		}, null);
	}

	public void togglePlayback() {
        if(PartyClient.get().active()){
            PartyClient.get().controls(PartyClient.get().room().playing()?com.saymuc.spotifymod.party.RoomProtocol.Action.PAUSE:com.saymuc.spotifymod.party.RoomProtocol.Action.RESUME,0);return;
        }
		submit(() -> {
			Player p = player;
			previousPress.reset();
            if(transport.retrying()&&reconnectPlayback.get()!=null){
                userPaused=true;cancelReconnectPlayback();recovery.cancel();return null;
            }
			if (canControlTrack(p)) {userPaused=state.get().playing();if(userPaused)recovery.cancel();p.playPause();}
			return null;
		}, null);
	}

	public void adjustVolume(boolean increase) {
        if(PartyClient.get().localGuest()){PartyClient.get().localVolume(VolumeSteps.adjust(PartyClient.get().localVolume(),increase));return;}
		submit(() -> {
			Player p = player;
			if (hasPremium()&&p != null) applyVolume(p, VolumeSteps.adjust(state.get().volume(), increase));
			return null;
		}, null);
	}

	private boolean canControlTrack(Player p) {
		PlaybackState snapshot = state.get();
		return hasPremium() && p != null && !transportDown() && p.isReady() && !snapshot.uri().isEmpty() && !loadGate.isLoading();
	}

	public void seek(long positionMs) {
        if(PartyClient.get().controls(com.saymuc.spotifymod.party.RoomProtocol.Action.SEEK,positionMs))return;
		submit(() -> {
			Player p = player;
			previousPress.reset();
			if (canControlTrack(p))
				p.seek((int) Math.max(0, Math.min(Integer.MAX_VALUE, Math.min(positionMs, state.get().durationMs()))));
			return null;
		}, null);
	}

    public void toggleShuffle(Consumer<Exception> callback) {
        if(PartyClient.get().active()||!hasPremium())return;
        String playlist=playingPlaylist();
        if(!playlist.isEmpty())playPlaylist(playlist,!isShuffle(),callback==null?ex->{}:callback);
        else {setShuffle(!isShuffle());if(callback!=null)callback.accept(null);}
    }

	public void setShuffle(boolean on) {
        if(PartyClient.get().active()||!hasPremium())return;
		shuffle = on;
		submit(() -> {
			Player p = player;
			if (p != null) p.setShuffle(on);
			return null;
		}, null);
	}

	/**
	 * Whether shuffle is on. librespot has no getter, so this is what the player last set.
	 * shortcut: a shuffle toggled from another Spotify Connect client is not reflected here.
	 */
	public boolean isShuffle() {
		return shuffle;
	}

	public void setVolume(int percent) {
        if(PartyClient.get().localGuest()){PartyClient.get().localVolume(percent);return;}
		submit(() -> {
			Player p = player;
			if (hasPremium()&&p != null) applyVolume(p, percent);
			return null;
		}, null);
	}

	private void applyVolume(Player p, int percent) {
		// Publish only after the same absolute command used by the slider succeeds.
		// Rapid taps build on the requested value before the asynchronous volume event.
		VolumeSteps.apply(percent,Player.VOLUME_MAX,p::setVolume,
				value -> state.updateAndGet(s -> s.withVolume(value)));
	}

	public void close() {
		long generation=worldGeneration.incrementAndGet();partyGeneration.incrementAndGet();
        connectionFeedback.reset(generation);resetTransport();
		playlistCache.clear();lyricCache.clear();
		playlistRequest.incrementAndGet();
		worker.execute(this::closeConnection);
	}

	/** Always reset the state, even if a partially constructed player fails to close. */
	private void closeConnection() {
        Player oldPlayer;
        Session oldSession;
        synchronized(transport){
            oldPlayer=player;oldSession=session;
            player=null;session=null;
        }
		displayName = null;
		playingPlaylist="";
		pendingPlaylist.set(null);
		browser.clear();
		playlistCache.clear();lyricCache.clear();recovery.reset();playlistWindow=null;restorePosition=null;intendedUri="";lastEndedUri="";userPaused=false;connectionStatus="";
		shuffle = false;
		previousPress.reset();
		state.set(PlaybackState.EMPTY);
		lyrics.set(Lyrics.NONE);
		synchronized (playhead) { playhead.reset(); }
		loadGate.end();
		try {
			if (oldPlayer != null) oldPlayer.close();
		} catch (Exception | LinkageError ex) {
			CoreLog.LOGGER.warn("Error closing Spotify player ({})", ex.getClass().getSimpleName());
		} finally {
			try {
				if (oldSession != null) oldSession.close();
			} catch (Exception | LinkageError ex) {
				CoreLog.LOGGER.warn("Error closing Spotify session ({})", ex.getClass().getSimpleName());
			}
		}
	}

	/** Runs a librespot task on the worker and reports success ({@code null}) or failure on the render thread. */
	private void submit(Callable<?> work, Consumer<Exception> onComplete) {
		long generation=worldGeneration.get();
		worker.execute(() -> {
			if(generation!=worldGeneration.get())return;
			Exception error = null;
			try {
				work.call();
			} catch (Exception ex) {
				error = ex;
			} catch (LinkageError ex) {
                // Library incompatibilities are not transient network failures. Don't leave a
                // GUI callback waiting forever or report a partially initialized player as connected.
                if(session!=null||player!=null)closeConnection();
                error=linkageFailure(ex);
            }
            if(error!=null&&generation==worldGeneration.get()){
                Throwable cause=error.getCause() instanceof LinkageError?error.getCause():error;
                if(cause instanceof LinkageError&&onComplete==null)ReportDiagnostics.record(ReportPayload.Event.OPERATION,cause);
                else ReportDiagnostics.recordQuiet(ReportPayload.Event.OPERATION,cause);
            }
            if (error != null && onComplete == null)
				CoreLog.LOGGER.warn("Spotify operation failed", error);
			if (onComplete != null) {
				Exception result = error;
				ClientPlatform.get().execute(() -> {if(generation==worldGeneration.get())onComplete.accept(result);});
			}
		});
	}

    private static IllegalStateException linkageFailure(LinkageError ex){
        return new IllegalStateException("Biblioteca Spotify incompatível com esta instalação do mod.",ex);
    }

    private void loginStoredBlocking(long generation) throws Exception {
        if(generation!=worldGeneration.get()||session!=null)return;
        File credentials=credentialsFile();
        if(!credentials.isFile())throw new java.io.FileNotFoundException("Stored Spotify credentials unavailable");
        try{
            CoreLog.LOGGER.info("Spotify saved-session login started");
            Session connected=storedConnector.connect(credentials);
            if(generation!=worldGeneration.get()){
                connected.close();return;
            }
            session=connected;
            CoreLog.LOGGER.info("Spotify session authenticated; initializing player");
            finishLogin();
        }catch(LinkageError ex){
            if(session!=null||player!=null)closeConnection();
            throw linkageFailure(ex);
        }catch(Exception ex){
            if(session!=null||player!=null)closeConnection();
            throw ex;
        }
    }

	private void loginBlocking(Consumer<String> onAuthUrl) throws Exception {
        long generation=worldGeneration.get();
		if (session != null) return;

		File credentials = credentialsFile();
		Session.Builder builder = newBuilder(credentials);

		if (credentials.exists()) {
			try {
				session = builder.stored(credentials).create();
			} catch (Exception ex) {
				// Stored login failed; offer fresh OAuth without deleting cached credentials.
				CoreLog.LOGGER.warn("Stored Spotify login failed, re-authenticating", ex);
				// Keep saved credentials until successful re-authorization replaces them.
			}
		}

		if (session == null) {
			// flow() calls getAuthUrl(), so overriding it captures the exact URL (and its PKCE
			// pair) that the flow will use, letting the UI show the full link.
			try (OAuth oauth = new OAuth(MercuryRequests.KEYMASTER_CLIENT_ID, OAUTH_REDIRECT) {
				@Override
				public String getAuthUrl() {
					String url = super.getAuthUrl();
					ClientPlatform.get().execute(() -> {if(generation==worldGeneration.get())onAuthUrl.accept(url);});
					return url;
				}
			}) {
				builder.credentials(oauth.flow());
			}
			session = builder.create();
		}

        if(generation!=worldGeneration.get()){closeConnection();return;}
		try {
			finishLogin();
            synchronized(transport){
                if(generation==worldGeneration.get()&&!recovery.disconnected())transport.established(transportClock.getAsLong());
            }
		} catch (Exception ex) {
			closeConnection();
			throw ex;
		}
	}

	private File credentialsFile() {
		return new File(stateDir, "credentials.json");
	}

    Session.Configuration sessionConfiguration(File credentials) {
        return new Session.Configuration.Builder()
				.setStoreCredentials(true)
				.setStoredCredentialsFile(credentials)
				.setCacheEnabled(true)
				.setCacheDir(new File(stateDir, "cache"))
                .setConnectionTimeout(10) // librespot schedules the next AP timeout at 120 + this many seconds
				.build();
    }

	private Session.Builder newBuilder(File credentials) {
		return new Session.Builder(sessionConfiguration(credentials)).setDeviceName(preferences.get().deviceName());
	}

	/** Creates the player, subscribes to its events and resolves the friendly account name. */
	private void finishLogin() throws Exception {
		// Create the player first: its DeviceStateHandler registers the dealer listener that
		// receives the connection id, which the dealer may push as soon as the session is up.
		// Any slow work (resolving the display name hits the network) must come after that.
		PlayerConfiguration playerConf = new PlayerConfiguration.Builder()
				.setOutput(PlayerConfiguration.AudioOutput.MIXER)
				.setPreferredQuality(AudioQuality.valueOf(preferences.get().audioQuality().name()))
				.setVolumeSteps(20)
                .setPreloadEnabled(true)
				.setMixerSearchKeywords(new String[0]) // librespot NPEs if this is null; empty = default mixer
				.build();
		Session active=session;long generation=worldGeneration.get();
        active.addReconnectionListener(new Session.ReconnectionListener(){
            public void onConnectionDropped(){
                synchronized(transport){
                    if(active!=session||generation!=worldGeneration.get())return;
                    boolean first=transport.dropped(transportClock.getAsLong());
                    if(first)reconnectPlayback.set(captureReconnectPlayback());
                    recovery.dropped();connectionStatus="Reconectando ao Spotify...";
                    connectionNotice(generation,ConnectionFeedback.Event.RECONNECTING);
                    if(first)CoreLog.LOGGER.warn("Spotify connection dropped; waiting for session recovery");
                }
            }
            public void onConnectionEstablished(){
                synchronized(transport){
                    if(active!=session||generation!=worldGeneration.get())return;
                    recovery.established(System.nanoTime());
                    if(!transport.nativeEstablished(transportClock.getAsLong()))return;
                    reconnectPlayback.set(null);
                    connectionStatus=recovery.waiting()?"Aguardando retomada...":"";
                    connectionNotice(generation,ConnectionFeedback.Event.RESTORED);
                    CoreLog.LOGGER.info("Spotify connection recovered");
                }
            }
        });
        player = new Player(playerConf, session);
        CoreLog.LOGGER.info("Spotify player constructed");
		player.addEventsListener(new PlaybackEvents());
		// Default to 20% so the mod doesn't blast at the account's previous volume.
		player.setVolume(Player.VOLUME_MAX * 20 / 100);
		state.set(PlaybackState.EMPTY.withVolume(20));

		displayName = resolveDisplayName();

		// The device is announced a moment after the session connects; until then the player
		// isn't ready and loading a context would throw. We don't block here (that delays the
		// login feedback); play() checks readiness itself before loading.
		if (player.isReady()) CoreLog.LOGGER.info("Spotify session ready as {}", displayName);
		else CoreLog.LOGGER.info("Spotify session connected as {}, waiting for the device", displayName);
	}

	/**
	 * For OAuth logins Spotify reports the account id (not a readable name) as the session
	 * username. The Web API {@code /v1/me} rate-limits librespot's token (429), so use the
	 * internal user-profile endpoint (authenticated spclient) instead. Falls back to the id.
	 */
	private String resolveDisplayName() {
		try {
			JsonObject profile = session.api().getUserProfile(session.username(), null, null);
			if (profile.has("name") && !profile.get("name").isJsonNull()) {
				String name = profile.get("name").getAsString();
				if (!name.isBlank()) return name;
			}
		} catch (Exception ex) {
			CoreLog.LOGGER.warn("Could not fetch Spotify display name, using account id", ex);
		}
		return session.username();
	}

	/** Translates every librespot player event into a new {@link PlaybackState} snapshot. */
	private final class PlaybackEvents implements Player.EventsListener {
		@Override
		public void onContextChanged(Player player, String contextUri) {
			if (player != SpotifyService.this.player) return;
		}

		@Override
		public void onTrackChanged(Player player, PlayableId id, MetadataWrapper wrapper, boolean transitioning) {
			if (player != SpotifyService.this.player) return;
            if(id!=null){
                String uri=id.toSpotifyUri();intendedUri=uri;userPaused=false;
                lastEndedUri="";recovery.trackChanged();
                if(!uri.equals(state.get().uri()))lastQueueProbe=0;
                var w=playlistWindow;
                if(w!=null)worker.execute(()->{
                    if(player!=SpotifyService.this.player||playlistWindow!=w)return;
                    try{w.observed(uri,player::addToQueue);if(!w.active()){playlistWindow=null;playingPlaylist="";}}
                    catch(RuntimeException ex){CoreLog.LOGGER.warn("Could not replenish Spotify playlist queue",ex);}
                });
                var hit=lyricCache.get(uri,System.nanoTime());lyrics.set(hit==null?Lyrics.NONE.withUri(uri):hit);
            }
            // The track-changed event often arrives before its metadata (wrapper == null). Record the
			// URI from the id anyway so the UI stops showing "nothing playing"; onMetadataAvailable
			// then fills in title/artist/duration.
			if (wrapper != null) {
				String uri = id != null ? id.toSpotifyUri() : wrapper.id.toSpotifyUri();
				state.updateAndGet(s -> trackState(s, uri, wrapper).withPosition(0));
			} else if (id != null) {
				state.updateAndGet(s -> s.withUri(id.toSpotifyUri()));
			}
			// Automatic next-track transitions do not necessarily emit a resume event.
			if(!transitioning)state.updateAndGet(s->s.withPlaying(true));
			// A new track restarts the clock, so the interpolated playhead must restart with it.
			anchorPlayhead(0);
		}

		@Override
		public void onMetadataAvailable(Player player, MetadataWrapper wrapper) {
			if (player != SpotifyService.this.player) return;
			if (wrapper == null) return;
			String uri = wrapper.id != null ? wrapper.id.toSpotifyUri() : state.get().uri();
			state.updateAndGet(s -> s.uri().isEmpty() || s.uri().equals(uri) ? trackState(s, uri, wrapper) : s);
			if(!state.get().buffering()&&!loadGate.isLoading())confirmPlaylist(player);
		}

		@Override
		public void onPlaybackEnded(Player player) {
			if (player != SpotifyService.this.player) return;
            lastEndedUri=state.get().uri();lastEndedAt=System.nanoTime();
			state.updateAndGet(s -> s.withPlaying(false).withBuffering(false));
			anchorPlayhead(state.get().positionMs());
			loadGate.end();
		}

		@Override
		public void onPlaybackPaused(Player player, long position) {
			if (player != SpotifyService.this.player) return;
			userPaused=true;recovery.cancel();
            state.updateAndGet(s -> s.withPlaying(false).withPosition(position));
			anchorPlayhead(position);
		}

		@Override
		public void onPlaybackResumed(Player player, long position) {
			if (player != SpotifyService.this.player) return;
			userPaused=false;
            state.updateAndGet(s -> s.withPlaying(true).withPosition(position));
			anchorPlayhead(position);
			if(!state.get().buffering()&&!loadGate.isLoading())confirmPlaylist(player);
		}

		@Override
		public void onPlaybackFailed(Player player, Exception ex) {
			if (player != SpotifyService.this.player) return;
			failPendingPlaylist(player,ex);
            CoreLog.LOGGER.warn("Spotify playback failed: uri={}, reconnecting={}",intendedUri,recovery.disconnected(),ex);
            if(!userPaused)recovery.failed(intendedUri,state.get().positionMs(),System.nanoTime());
            reportPlaybackFailure(ex);
            connectionStatus=recovery.exhausted()?"Falha na reprodução — reconecte":"Falha de áudio — aguardando recuperação";
			state.updateAndGet(s -> s.withPlaying(false).withBuffering(false));
			anchorPlayhead(state.get().positionMs());
			loadGate.end();
		}

		@Override
		public void onTrackSeeked(Player player, long position) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withPosition(position));
			anchorPlayhead(position);
		}

		@Override
		public void onPlaybackHaltStateChanged(Player player, boolean halted, long position) {
			if (player != SpotifyService.this.player) return;
            if(halted&&!userPaused){recovery.loading(System.nanoTime());loadGate.markLoading(System.nanoTime());}
            else if(!halted){recovery.finished();loadGate.end();if(!recovery.disconnected())connectionStatus="";}
			state.updateAndGet(s -> s.withBuffering(halted).withPosition(position));
			anchorPlayhead(position);
		}

		@Override
		public void onInactiveSession(Player player, boolean inactive) {
			if (player != SpotifyService.this.player) return;
            if(inactive){userPaused=true;cancelReconnectPlayback();recovery.cancel();}
		}

		@Override
		public void onVolumeChanged(Player player, float volume) {
			if (player != SpotifyService.this.player) return;
			// librespot already hands this over as a 0..1 fraction (value / VOLUME_MAX).
			state.updateAndGet(s -> s.withVolume(Math.round(volume * 100f)));
		}

		@Override
		public void onPanicState(Player player) {
			if (player != SpotifyService.this.player) return;
            var before=state.get();
            boolean wasActive=before.playing()||before.buffering()||loadGate.isLoading();
			state.updateAndGet(s -> s.withPlaying(false).withBuffering(false));
			failPendingPlaylist(player,new IllegalStateException("Spotify recusou a reprodução da playlist."));
            long now=System.nanoTime();
            boolean justEnded=(!lastEndedUri.isEmpty()&&lastEndedUri.equals(intendedUri)&&now-lastEndedAt<30_000_000_000L)
                    ||(before.uri().equals(intendedUri)&&before.durationMs()>2000&&before.positionMs()>=before.durationMs()-1500);
            if(!userPaused)recovery.panic(intendedUri,before.positionMs(),now,wasActive,justEnded);
            if(recovery.waiting())connectionStatus=recovery.disconnected()?"Reconectando ao Spotify...":"Falha de áudio — aguardando recuperação";
            else if(recovery.exhausted())connectionStatus="Falha na reprodução — reconecte";
			// A failed load panics the player without firing playbackFailed, so release the gate here too.
			loadGate.end();
		}

		@Override
		public void onStartedLoading(Player player) {
			if (player != SpotifyService.this.player) return;
			recovery.loading(System.nanoTime());loadGate.markLoading(System.nanoTime());
            state.updateAndGet(s -> s.withBuffering(true));
		}

		@Override
		public void onFinishedLoading(Player player) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withBuffering(false));
            recovery.finished();if(!recovery.disconnected())connectionStatus="";
            var resume=restorePosition;restorePosition=null;
            if(resume!=null&&resume.position()>0)worker.execute(()->{
                if(player==SpotifyService.this.player&&!userPaused&&resume.uri().equals(state.get().uri())&&!transportDown())
                    try{player.seek((int)Math.min(resume.position(),Math.max(0,state.get().durationMs()-1000)));}
                    catch(RuntimeException ex){CoreLog.LOGGER.debug("Could not restore playhead",ex);}
            });
            loadGate.end();
            confirmPlaylist(player);
		}
	}

	private void confirmPlaylist(Player p) {
		var pending=pendingPlaylist.get();
		if(pending!=null&&pending.player()==p)worker.execute(()->{
			if(p==player&&pending.uri().equals(state.get().uri())&&state.get().playing())
				completePlaylist(pending,null);
		});
	}

	private static PlaybackState trackState(PlaybackState s, String uri, MetadataWrapper wrapper) {
        String cover=coverId(wrapper);
        if(RoomPlaybackView.coverUrl(cover).isEmpty()&&uri.equals(s.uri()))cover=s.coverId();
		return s.withTrack(uri, nz(wrapper.getName()), nz(wrapper.getArtist()), nz(wrapper.getAlbumName()),
				wrapper.duration(), cover);
	}

	/** Largest available cover image's file id as a stable cache key, or "" when there is none. */
	private static String coverId(MetadataWrapper wrapper) {
        String id=coverId(wrapper.getCoverImage());
        if(id.isEmpty()&&wrapper.track!=null)return albumCoverId(wrapper.track.getAlbum(),"");
        return id;
	}

	/** The largest image in a cover group, as the file id Spotify's image CDN is addressed by. */
    static String coverId(Metadata.ImageGroup cover) {
        return cover==null?"":bestCoverId(cover.getImageList(),"");
    }

    /** Some releases supply legacy album covers rather than a cover group. */
    static String albumCoverId(Metadata.Album album,String excludedUrl){
        if(album==null)return "";
        String id=bestCoverId(album.getCoverGroup().getImageList(),excludedUrl);
        return id.isEmpty()?bestCoverId(album.getCoverList(),excludedUrl):id;
    }
    private static String bestCoverId(List<Metadata.Image> images,String excludedUrl){
        Metadata.Image best=null;
        for(Metadata.Image image:images){
            if(!image.hasFileId()||image.getFileId().size()<20||image.getFileId().size()>32)continue;
            String id=hex(image.getFileId().toByteArray());
            if((IMAGE_URL+id).equalsIgnoreCase(excludedUrl))continue;
            if(best==null||image.getWidth()>best.getWidth())best=image;
        }
        return best==null?"":hex(best.getFileId().toByteArray());
    }
    static String albumCoverUrl(Metadata.Album album,String excludedUrl){
        String id=albumCoverId(album,excludedUrl);
        return id.isEmpty()?"":IMAGE_URL+id;
    }

	/** Spotify's public image CDN, the same template librespot uses to fetch covers. */
	private static final String IMAGE_URL = "https://i.scdn.co/image/";

	/** A cover group's public URL, or "" when the group carries no usable image. */
	static String coverUrl(Metadata.ImageGroup cover) {
		String id = coverId(cover);
		return id.isEmpty() ? "" : IMAGE_URL + id;
	}

	/** A playlist stores its cover as an image file id, the same key the image CDN is addressed by. */
	static String coverUrl(ByteString picture) {
		return picture.isEmpty() ? "" : IMAGE_URL + hex(picture.toByteArray());
	}

	/** Every artist on a track, joined as "A, B". */
	static String artists(Metadata.Track track) {
		StringBuilder names = new StringBuilder();
		for (Metadata.Artist artist : track.getArtistList()) {
			if (names.length() > 0) names.append(", ");
			names.append(artist.getName());
		}
		return names.toString();
	}

	static String hex(byte[] bytes) {
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes)
			sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
		return sb.toString();
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

	/** Accepts Spotify URIs and valid share links, including localized links. */
	public static String toUri(String input) {
		return SpotifyUri.parse(input);
	}

	private Player player() {
		if (player == null) throw new IllegalStateException("Not logged in. Run /spotify login first.");
		return player;
	}

	/**
	 * The device only becomes ready once Spotify pushes our connection id over the dealer; calling
	 * {@code load} before that makes librespot throw on its own queue thread. Fail promptly instead.
	 */
	private Player readyPlayer() throws Exception {
        if(!hasPremium())throw new IllegalStateException("Spotify Premium necessário para reproduzir.");
        if(transportDown()||session!=null&&session.reconnecting())throw new IllegalStateException("Spotify está reconectando; aguarde alguns segundos.");
		Player p = player();
		if (!p.isReady())
			throw new IllegalStateException("Spotify ainda não está pronto, tente novamente em alguns segundos.");
		return p;
	}

}
