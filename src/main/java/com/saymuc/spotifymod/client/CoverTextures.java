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
 * stays cached when the player returns to it. Every method here must run on the render thread.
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
			DynamicTexture texture = new DynamicTexture(() -> "spotify cover", decode(bytes));
			Minecraft.getInstance().getTextureManager().register(id, texture);
			CACHE.put(uri, id);
			SpotifyMod.LOGGER.info("Registered Spotify cover texture {}", id);
		} catch (IOException ex) {
			SpotifyMod.LOGGER.warn("Could not decode Spotify cover for {}", uri, ex);
			CACHE.put(uri, null);
		}
	}

	/**
	 * Spotify serves covers as JPEG; {@link NativeImage#read} only understands PNG, so fall back
	 * to ImageIO and re-encode to PNG for any non-PNG image (covers and search thumbnails alike).
	 */
	private static NativeImage decode(byte[] bytes) throws IOException {
		try {
			return NativeImage.read(bytes);
		} catch (IOException notPng) {
			BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
			if (image == null) throw notPng;
			ByteArrayOutputStream png = new ByteArrayOutputStream();
			if (!ImageIO.write(image, "png", png)) throw notPng;
			return NativeImage.read(png.toByteArray());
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
