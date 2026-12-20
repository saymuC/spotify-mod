package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverTexturesTest {

	@Test
	void passesPngBytesThroughUntouched() throws IOException {
		byte[] png = imageBytes("png");
		assertSame(png, CoverTextures.toPng(png));
	}

	@Test
	void reencodesJpegAsPng() throws IOException {
		byte[] jpeg = imageBytes("jpg");
		byte[] out = CoverTextures.toPng(jpeg);

		assertNotNull(out);
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(out));
		assertNotNull(decoded);
		assertEquals(2, decoded.getWidth());
		assertEquals(3, decoded.getHeight());
	}

	@Test
	void nullAndEmptyPassThrough() {
		assertNull(CoverTextures.toPng(null));
		assertEquals(0, CoverTextures.toPng(new byte[0]).length);
	}

	@Test
	void unusableBytesBecomeNull() {
		assertNull(CoverTextures.toPng("this is not an image".getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void unknownUriHasNothingCached() {
		assertFalse(CoverTextures.has("spotify:track:never-seen"));
		assertNull(CoverTextures.get("spotify:track:never-seen"));
	}

	/** A tiny valid image in the given format, written with the JDK's own encoders. */
	private static byte[] imageBytes(String format) throws IOException {
		BufferedImage image = new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(ImageIO.write(image, format, out), "no " + format + " writer available");
		return out.toByteArray();
	}
}
