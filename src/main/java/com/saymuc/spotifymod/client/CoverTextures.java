package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.saymuc.spotifymod.SpotifyMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Album covers registered as GPU textures, keyed by track URI so each track is decoded once and
 * stays cached when the player returns to it. {@link #put}/{@link #get} touch the texture manager
 * and must run on the render thread; {@link #toPng} is plain CPU and must not.
 */
public final class CoverTextures {
	/** How many decoded covers may stay on the GPU at once. */
	private static final int MAX_COVERS = 128;
	static final int MAX_COVER_BYTES = 8 * 1024 * 1024;
	static final int MAX_TEXTURE_EDGE = 384;
	private static final int MAX_SOURCE_EDGE = 4096;

	private static final CoverCache<String, Identifier> CACHE = new CoverCache<>(
            MAX_COVERS, Duration.ofSeconds(30).toNanos(), System::nanoTime,
            id -> Minecraft.getInstance().getTextureManager().release(id));

	private CoverTextures() {
	}

	/** True once this URI has been handled (texture registered, or known to have no cover). */
	public static boolean has(String uri) {
		return CACHE.has(uri);
	}

	/** The texture registered for a URI, or {@code null} when there is none. */
	public static Identifier get(String uri) {
		return CACHE.get(uri);
	}

	/** Decodes cover bytes into a texture and registers it. Must run on the render thread. */
	public static void put(String uri, byte[] bytes) {
		if (bytes == null || bytes.length == 0) {
			CACHE.failed(uri);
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
			CACHE.failed(uri);
		}
	}

	/** Bounded input, including HTTP responses without a Content-Length header. */
	static byte[] readBounded(InputStream input, int limit) throws IOException {
		byte[] raw = input.readNBytes(limit + 1);
		return raw.length > limit ? null : raw;
	}

	/**
	 * Preflights dimensions, then downsamples on the download thread before texture registration.
	 * A 384px edge is enough for the largest panel and bounds the cache's raw RGBA pixels to
	 * about 72 MiB for 128 square covers (excluding driver overhead). Small PNGs pass through.
	 */
	public static byte[] toPng(byte[] bytes) {
		if (bytes == null || bytes.length == 0) return bytes;
		if (bytes.length > MAX_COVER_BYTES) return null;
		try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
			var readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) return null;
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				int width = reader.getWidth(0), height = reader.getHeight(0);
				int edge = Math.max(width, height);
				if (width <= 0 || height <= 0 || edge > MAX_SOURCE_EDGE) return null;
				if (edge <= MAX_TEXTURE_EDGE && reader.getFormatName().equalsIgnoreCase("png")) return bytes;
				int step = Math.max(1, (edge + MAX_TEXTURE_EDGE - 1) / MAX_TEXTURE_EDGE);
				var params = reader.getDefaultReadParam();
				params.setSourceSubsampling(step, step, 0, 0);
				BufferedImage image = reader.read(0, params);
				if (image == null) return null;
				ByteArrayOutputStream png = new ByteArrayOutputStream();
				return ImageIO.write(image, "png", png) ? png.toByteArray() : null;
			} finally { reader.dispose(); }
		} catch (IOException | RuntimeException notAnImage) {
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
