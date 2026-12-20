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

	@Test
	void largeCoversAreBoundedBeforeGpuUpload() throws IOException {
		for (String format : new String[]{"png", "jpg"}) {
			byte[] source = imageBytes(format, 1080, 540);
			byte[] png = CoverTextures.toPng(source);
			assertNotNull(png);
			BufferedImage result = ImageIO.read(new ByteArrayInputStream(png));
			assertTrue(result.getWidth() <= CoverTextures.MAX_TEXTURE_EDGE);
			assertTrue(result.getHeight() <= CoverTextures.MAX_TEXTURE_EDGE);
			assertEquals(2.0, (double) result.getWidth() / result.getHeight(), 0.01);
		}
	}

	@Test
	void excessiveImageDimensionsAreRejected() throws IOException {
		assertNull(CoverTextures.toPng(imageBytes("png", 4097, 1)));
		assertNull(CoverTextures.toPng(new byte[CoverTextures.MAX_COVER_BYTES + 1]));
	}

	@Test
	void streamsWithoutContentLengthAreBounded() throws IOException {
		assertEquals(3, CoverTextures.readBounded(new ByteArrayInputStream(new byte[3]), 3).length);
		assertNull(CoverTextures.readBounded(new ByteArrayInputStream(new byte[4]), 3));
		assertEquals(2, CoverTextures.readBounded(new ByteArrayInputStream(new byte[2]), 3).length);
	}

	/** A tiny valid image in the given format, written with the JDK's own encoders. */
	private static byte[] imageBytes(String format) throws IOException {
		return imageBytes(format, 2, 3);
	}
	private static byte[] imageBytes(String format, int width, int height) throws IOException {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		assertTrue(ImageIO.write(image, format, out), "no " + format + " writer available");
		return out.toByteArray();
	}
}
