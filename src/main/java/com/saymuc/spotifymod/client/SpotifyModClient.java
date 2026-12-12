package com.saymuc.spotifymod.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public class SpotifyModClient implements ClientModInitializer {
	private static SpotifyService spotify;

	@Override
	public void onInitializeClient() {
		spotify = new SpotifyService(FabricLoader.getInstance().getConfigDir().resolve("spotify-mod").toFile());
		registerCommands();
	}

	private void registerCommands() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
				ClientCommandManager.literal("spotify")
						.then(ClientCommandManager.literal("login").executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal("Entrando no Spotify — confira o navegador."));
							var source = ctx.getSource();
							Thread thread = new Thread(() -> {
								try {
									spotify.login();
								} catch (Exception ex) {
									SpotifyMod.LOGGER.error("Spotify login failed", ex);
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

	/** Reports an error in chat, hopping to the client thread so background callers are safe. */
	private static void sendError(FabricClientCommandSource source, Exception ex) {
		String msg = ex.getMessage() == null ? ex.toString() : ex.getMessage();
		Minecraft.getInstance().execute(() -> source.sendError(Component.literal(msg)));
	}
}
