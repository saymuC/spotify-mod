package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.saymuc.spotifymod.SpotifyMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Album covers registered as GPU textures, keyed by track URI so each track is decoded once and
 * stays cached when the player returns to it. {@link #put}/{@link #get} touch the texture manager
 * and must run on the render thread; {@link #toPng} is plain CPU and must not.
 */
public final class CoverTextures {
	/** uri -> texture id, or a null value once the uri is known to have no cover. */
	// shortcut: covers are never evicted, so GPU memory grows with the number of distinct tracks
	// played; add an LRU + TextureManager.release if long sessions matter.
	private static final Map<String, Identifier> CACHE = new HashMap<>();

	private CoverTextures() {
	}

	/** True once this URI has been handled (texture registered, or known to have no cover). */
	public static boolean has(String uri) {
		return CACHE.containsKey(uri);
	}

	/** The texture registered for a URI, or {@code null} when there is none. */
	public static Identifier get(String uri) {
		return CACHE.get(uri);
	}

	/** Decodes cover bytes into a texture and registers it. Must run on the render thread. */
	public static void put(String uri, byte[] bytes) {
		if (bytes == null || bytes.length == 0) {
			CACHE.put(uri, null); // no cover: remember so we don't retry every tick
			return;
		}
		Identifier id = textureId(uri);
		try {
			DynamicTexture texture = new DynamicTexture(() -> "spotify cover", NativeImage.read(bytes));
			Minecraft.getInstance().getTextureManager().register(id, texture);
			CACHE.put(uri, id);
			SpotifyMod.LOGGER.info("Registered Spotify cover texture {}", id);
		} catch (IOException ex) {
			SpotifyMod.LOGGER.warn("Could not decode Spotify cover for {}", uri, ex);
			CACHE.put(uri, null);
		}
	}

	/**
	 * Spotify serves covers as JPEG, which {@link NativeImage#read} does not understand, so anything
	 * that is not already PNG is re-encoded. This is the slow part (tens of ms per cover), and it is
	 * pure CPU with no GL, so it runs on the download thread: decoding a whole playlist of covers on
	 * the render thread stalls the game for seconds. Returns {@code null} if the bytes are unusable.
	 */
	public static byte[] toPng(byte[] bytes) {
		if (bytes == null || bytes.length == 0) return bytes;
		if (bytes.length > 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N'
				&& bytes[3] == 'G') return bytes;
		try {
			BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
			if (image == null) return null;
			ByteArrayOutputStream png = new ByteArrayOutputStream();
			return ImageIO.write(image, "png", png) ? png.toByteArray() : null;
		} catch (IOException notAnImage) {
			return null;
		}
	}

	/**
	 * A Spotify URI holds characters a texture path cannot ({@code :}, uppercase), so encode it to
	 * lowercase hex. Deterministic and collision-free, unlike stripping invalid characters.
	 */
	private static Identifier textureId(String uri) {
		StringBuilder path = new StringBuilder("cover/");
		for (byte b : uri.getBytes(StandardCharsets.UTF_8))
			path.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
		return Identifier.fromNamespaceAndPath("spotify_mod", path.toString());
	}
}
