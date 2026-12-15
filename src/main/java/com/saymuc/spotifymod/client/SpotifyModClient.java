package com.saymuc.spotifymod.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

public class SpotifyModClient implements ClientModInitializer {
	private static SpotifyService spotify;

	@Override
	public void onInitializeClient() {
		spotify = new SpotifyService(FabricLoader.getInstance().getConfigDir().resolve("spotify-mod").toFile());
		registerCommands();
		registerAutoConnect();
	}

	private void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
				ClientCommandManager.literal("spotify")
						.then(ClientCommandManager.literal("login").executes(ctx -> {
							var source = ctx.getSource();
							source.sendFeedback(Component.literal("Verificando o login do Spotify..."));
							Thread thread = new Thread(() -> {
								try {
									spotify.login(url -> Minecraft.getInstance().execute(
											() -> Minecraft.getInstance().setScreen(new SpotifyLoginScreen(url))));
									Component msg = connectedMessage();
									Minecraft.getInstance().execute(() -> {
										closeLoginScreen();
										source.sendFeedback(msg);
										showToast(msg);
									});
								} catch (Exception ex) {
									SpotifyMod.LOGGER.error("Spotify login failed", ex);
									Minecraft.getInstance().execute(SpotifyModClient::closeLoginScreen);
									sendError(source, ex);
								}
							}, "spotify-login");
							thread.setDaemon(true);
							thread.start();
							return 1;
						}))
						.then(ClientCommandManager.literal("play")
								.then(ClientCommandManager.argument("uri", StringArgumentType.greedyString()).executes(ctx -> {
									var source = ctx.getSource();
									String input = StringArgumentType.getString(ctx, "uri");
									source.sendFeedback(Component.literal("Carregando no Spotify..."));
									// Loading fetches the context over the network; keep it off the render
									// thread so the game doesn't freeze.
									Thread thread = new Thread(() -> {
										try {
											spotify.play(input);
										} catch (Exception ex) {
											sendError(source, ex);
										}
									}, "spotify-play");
									thread.setDaemon(true);
									thread.start();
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

	public static SpotifyService spotify() {
		return spotify;
	}

	/** Connects automatically when the player joins a world, if credentials were saved before. */
	private void registerAutoConnect() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			Thread thread = new Thread(() -> {
				try {
					if (!spotify.loginStored()) return; // no saved login yet: do nothing
					Component msg = connectedMessage();
					Minecraft.getInstance().execute(() -> showToast(msg));
				} catch (Exception ex) {
					SpotifyMod.LOGGER.warn("Spotify auto-connect failed", ex);
					Component msg = Component.literal(
							"Erro ao conectar o Spotify, tente novamente usando /spotify login").withStyle(ChatFormatting.RED);
					Minecraft.getInstance().execute(() -> {
						Minecraft.getInstance().gui.getChat().addMessage(msg);
						showToast(msg);
					});
				}
			}, "spotify-auto-connect");
			thread.setDaemon(true);
			thread.start();
		});
	}

	private static Component connectedMessage() {
		return Component.literal("Conectado com sucesso. " + spotify.displayName()).withStyle(ChatFormatting.GREEN);
	}

	/** Must run on the client thread. */
	private static void showToast(Component msg) {
		SystemToast.add(Minecraft.getInstance().getToastManager(),
				SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("Spotify"), msg);
	}

	/** Closes the login screen if it is the one currently open. Must run on the client thread. */
	private static void closeLoginScreen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen instanceof SpotifyLoginScreen) mc.setScreen(null);
	}

	/** Reports an error in chat, hopping to the client thread so background callers are safe. */
	private static void sendError(FabricClientCommandSource source, Exception ex) {
		String msg = ex.getMessage() == null ? ex.toString() : ex.getMessage();
		Minecraft.getInstance().execute(() -> source.sendError(Component.literal(msg)));
	}
}
