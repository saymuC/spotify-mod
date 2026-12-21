package com.saymuc.spotifymod;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SpotifyMod implements ModInitializer {
	public static final String MOD_ID = "spotify-mod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Spotify Mod initialised");
		com.saymuc.spotifymod.party.RoomServer.register();
	}
}
