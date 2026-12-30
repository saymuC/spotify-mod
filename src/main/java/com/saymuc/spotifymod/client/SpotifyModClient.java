package com.saymuc.spotifymod.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

public class SpotifyModClient implements ClientModInitializer {
	private static SpotifyService spotify;
	private static PreferencesStore preferences;
	private static boolean reconnecting; // client thread only

	@Override
	public void onInitializeClient() {
		var stateDir = FabricLoader.getInstance().getConfigDir().resolve("spotify-mod");
		preferences = new PreferencesStore(stateDir.resolve("config.json"),
				ex -> {com.saymuc.spotifymod.report.ReportDiagnostics.record(com.saymuc.spotifymod.report.ReportPayload.Event.CONFIG,ex);SpotifyMod.LOGGER.warn("Could not read or write Spotify preferences", ex);});
		spotify = new SpotifyService(stateDir.toFile(), preferences::get);
		ClientPlatform.install(new FabricClientPlatform());
		registerCommands();
		registerAutoConnect();
		SpotifyKeys.register();
        FabricPartyHooks.register();
		MiniPlayers.register(spotify, preferences);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {PartyClient.get().shutdown();spotify.close();preferences.close();});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			spotify.tick();
            PartyClient.get().tick();
            showConnectionNotice(client);
            if(client.player!=null&&client.level!=null){ErrorReportClient.notice();if(!(client.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen))UpdateClient.tick();}
			SpotifyKeys.tick(client, spotify, preferences);
			if (MiniPlayers.needsCover(client, spotify, preferences.get())) spotify.ensureCover();
			if (MiniPlayers.needsLyrics(client, spotify, preferences.get())) spotify.ensureLyrics();
		});
	}

	private void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
				ClientCommandManager.literal("spotify")
						.then(ClientCommandManager.literal("login").executes(ctx -> {
							var source = ctx.getSource();
							source.sendFeedback(Component.literal("Verificando o login do Spotify..."));
							spotify.login(
									url -> Minecraft.getInstance().setScreen(SharedMusicLoginScreen.select(null,url)),
									ex -> {
										if (ex != null) {
											SpotifyMod.LOGGER.error("Spotify login failed", ex);
											closeLoginScreen();
											sendError(source, ex);
										} else {
											Component msg = connectedMessage();
											closeLoginScreen();
											source.sendFeedback(msg);
											showToast(msg);
										}
									});
							return 1;
						}))
						.then(ClientCommandManager.literal("ui").executes(ctx -> {
							Minecraft.getInstance().setScreen(SharedMusicPlayerScreen.forWorld());
							return 1;
						}))
						.then(ClientCommandManager.literal("settings").executes(ctx -> {
							Minecraft.getInstance().setScreen(SharedMusicSettingsScreen.select(null));
							return 1;
						}))
                        .then(ClientCommandManager.literal("updates").executes(ctx -> {
                            Minecraft.getInstance().setScreen(new MusicUpdatesScreen(null));
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("report").executes(ctx -> {
                            Minecraft.getInstance().setScreen(new MusicReportScreen(null));
                            return 1;
                        }))
						.then(ClientCommandManager.literal("hud").executes(ctx -> {
							if(!spotify.playerMenusAllowed()){ctx.getSource().sendError(Component.literal("Spotify Premium ou uma sala de música é necessário."));return 0;}
							preferences.update(p -> p.withHud(!p.hudEnabled()));
							return 1;
						}))
						.then(ClientCommandManager.literal("play")
								.then(ClientCommandManager.argument("uri", StringArgumentType.greedyString()).executes(ctx -> {
									var source = ctx.getSource();
									String input = StringArgumentType.getString(ctx, "uri");
									source.sendFeedback(Component.literal("Carregando no Spotify..."));
									spotify.play(input, ex -> {
										if (ex != null) sendError(source, ex);
									});
									return 1;
								})))
						.then(ClientCommandManager.literal("pause").executes(ctx -> {
							spotify.pause();
							return 1;
						}))
						.then(ClientCommandManager.literal("resume").executes(ctx -> {
							spotify.resume();
							return 1;
						}))
						.then(ClientCommandManager.literal("next").executes(ctx -> {
							spotify.next();
							return 1;
						}))
						.then(ClientCommandManager.literal("previous").executes(ctx -> {
							spotify.previous();
							return 1;
						}))
						.then(ClientCommandManager.literal("volume")
								.then(ClientCommandManager.argument("percent", IntegerArgumentType.integer(0, 100)).executes(ctx -> {
									spotify.setVolume(IntegerArgumentType.getInteger(ctx, "percent"));
									return 1;
								})))));
	}

	static PreferencesStore preferences() { return preferences; }

	public static SpotifyService spotify() {
		return spotify;
	}

	/** Connects automatically when the player joins a world, if credentials were saved before. */
	private void registerAutoConnect() {
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {SpotifyScreen.resetWorld();SharedMusicPlayerScreen.resetWorld();spotify.close();});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			SpotifyScreen.resetWorld();SharedMusicPlayerScreen.resetWorld();
            spotify.loginStored(ex->{
                if(ex!=null){
                    SpotifyMod.LOGGER.warn("Spotify auto-connect failed",ex);
                    Minecraft.getInstance().gui.getChat().addMessage(Component.literal(
                            "Não foi possível conectar o Spotify. Use Reconectar nas configurações.").withStyle(ChatFormatting.RED));
                }
            });
		});
	}

    /** Drain only after the world has become visible; an early JOIN toast can otherwise expire on the loading screen. */
    static void showConnectionNotice(Minecraft client){
        if(client.level==null||client.player==null||client.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)return;
        var event=spotify.pollConnectionNotice();
        if(event==null)return;
        Component msg=switch(event){
            case CONNECTING->Component.literal("Conectando ao Spotify...");
            case RETRYING->Component.literal("Conexão instável. Tentando novamente...").withStyle(ChatFormatting.YELLOW);
            case CONNECTED->connectedMessage();
            case FAILED->Component.literal("Falha ao conectar. Use Reconectar nas configurações.").withStyle(ChatFormatting.RED);
            case RECONNECTING->Component.literal("Conexão perdida. Reconectando...").withStyle(ChatFormatting.YELLOW);
            case STILL_RECONNECTING->Component.literal("Ainda tentando reconectar. Verifique a conexão.").withStyle(ChatFormatting.YELLOW);
            case RESTORED->Component.literal("Conexão do Spotify restabelecida.").withStyle(ChatFormatting.GREEN);
        };
        showToast(msg);
    }

	private static Component connectedMessage() {
		return Component.literal("Conectado com sucesso. " + spotify.displayName()).withStyle(ChatFormatting.GREEN);
	}

	/** Opens the OAuth flow from the screen, and on success reopens it with the full UI. */
	public static void connectFromUi() {
		spotify.login(
				url -> Minecraft.getInstance().setScreen(SharedMusicLoginScreen.select(null,url)),
				ex -> {
					if (ex != null) {
						SpotifyMod.LOGGER.error("Spotify login failed", ex);
						closeLoginScreen();
						showToast(Component.literal(ex.getMessage() == null ? ex.toString() : ex.getMessage())
								.withStyle(ChatFormatting.RED));
					} else {
						closeLoginScreen();
						showToast(connectedMessage());
						// The login screen replaced the Spotify screen, so reopen it now that we are in.
						Minecraft.getInstance().setScreen(SharedMusicPlayerScreen.forWorld());
					}
				});
	}

	/** Explicit reconnect from settings, without deleting credentials. */
	static void reconnectFromSettings(net.minecraft.client.gui.screens.Screen parent) {
		if (reconnecting) return;
		reconnecting = true;
        showToast(Component.literal("Reconectando ao Spotify..."));
		spotify.reconnect(url -> Minecraft.getInstance().setScreen(SharedMusicLoginScreen.select(parent,url)), ex -> {
			reconnecting = false;
			Minecraft mc = Minecraft.getInstance();
			if (SharedMusicLoginScreen.isLogin(mc.screen)) mc.setScreen(parent);
			if (ex != null) {
				SpotifyMod.LOGGER.warn("Spotify reconnect failed", ex);
				showToast(Component.literal("Falha ao reconectar o Spotify.").withStyle(ChatFormatting.RED));
			} else showToast(connectedMessage());
		});
	}

	/** Shows a short toast at the top-right. Must run on the client thread. */
	public static void showToast(Component msg) {
		SystemToast.add(Minecraft.getInstance().getToastManager(),
				SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("Spotify"), msg);
	}

	/** Closes the login screen if it is the one currently open. Must run on the client thread. */
	private static void closeLoginScreen() {
		Minecraft mc = Minecraft.getInstance();
		if (SharedMusicLoginScreen.isLogin(mc.screen)) mc.setScreen(null);
	}

	/** Reports an error in chat. Must run on the client thread. */
	private static void sendError(FabricClientCommandSource source, Exception ex) {
		String msg = ex.getMessage() == null ? ex.toString() : ex.getMessage();
		source.sendError(Component.literal(msg));
	}
}
