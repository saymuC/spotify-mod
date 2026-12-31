package com.saymuc.spotifymod.client;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Game-independent, bounded artwork preprocessing on the download worker. */
final class CoverImages {
    static final int MAX_COVER_BYTES=8*1024*1024, MAX_TEXTURE_EDGE=384;
    private static final int MAX_SOURCE_EDGE=4096;
    /** Try the primary artwork first, then a distinct metadata fallback, never fail the worker. */
    static byte[] fetchWithFallback(String primary,java.util.function.Supplier<String> alternate,
                                     java.util.function.Function<String,byte[]> fetch){
        byte[] bytes=tryFetch(primary,fetch);
        if(bytes!=null&&bytes.length>0)return bytes;
        String fallback;
        try{fallback=alternate.get();}catch(RuntimeException ex){return null;}
        return fallback!=null&&!fallback.equals(primary)?tryFetch(fallback,fetch):null;
    }
    private static byte[] tryFetch(String url,java.util.function.Function<String,byte[]> fetch){
        if(url==null||url.isBlank())return null;
        try{return fetch.apply(url);}catch(RuntimeException ex){return null;}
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

}
