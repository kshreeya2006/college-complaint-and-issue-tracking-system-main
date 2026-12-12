package com.collegecomplaint.system.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Base64;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class ComplaintImageStorageServiceTest {

	private static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024 * 1024;
	private static final byte[] WEBP_FIXTURE = Base64.getDecoder().decode(
			"UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEAAUAmJaQAA3AA/v89");

	@TempDir
	Path temporaryDirectory;

	@Test
	void stagesValidJpegPngAndWebpUsingDetectedContentTypes() throws IOException {
		ComplaintImageStorageService storage = createStorage(Clock.systemUTC());

		assertEquals("image/jpeg", stageAndStore(storage, "photo.png", "image/png", imageBytes("jpg"))
				.mediaType());
		assertEquals("image/png", stageAndStore(storage, "photo.jpg", "text/plain", imageBytes("png"))
				.mediaType());
		ComplaintImageStorageService.StoredImage webp = stageAndStore(storage,
				"photo.jpg", "image/jpeg", WEBP_FIXTURE);
		assertEquals("image/webp", webp.mediaType());
		assertTrue(Files.exists(webp.path()));
		assertNotNull(UUID.fromString(webp.storageFilename()));
	}

	@Test
	void rejectsMalformedContentEvenWhenFilenameAndBrowserTypeAreAllowed() {
		ComplaintImageStorageService storage = createStorage(Clock.systemUTC());
		byte[] malformedJpeg = { (byte) 0xff, (byte) 0xd8, (byte) 0xff, 0x01, 0x02 };

		assertThrows(ComplaintImageStorageService.InvalidImageException.class,
				() -> storage.stage(file("evidence.jpg", "image/jpeg", malformedJpeg), 10L));
	}

	@Test
	void rejectsUnsupportedEmptyAndOversizedFiles() throws IOException {
		ComplaintImageStorageService storage = createStorage(Clock.systemUTC());
		byte[] gif = imageBytes("gif");

		assertThrows(ComplaintImageStorageService.InvalidImageException.class,
				() -> storage.stage(file("evidence.gif", "image/gif", gif), 10L));
		assertThrows(ComplaintImageStorageService.InvalidImageException.class,
				() -> storage.stage(file("empty.png", "image/png", new byte[0]), 10L));
		assertThrows(ComplaintImageStorageService.InvalidImageException.class,
				() -> storage.stage(file("large.png", "image/png",
						new byte[(int) MAX_IMAGE_SIZE_BYTES + 1]), 10L));
	}

	@Test
	void storedNamesAreUuidBasedAndDoNotUseTheOriginalFilename() throws IOException {
		ComplaintImageStorageService storage = createStorage(Clock.systemUTC());

		ComplaintImageStorageService.StoredImage stored = stageAndStore(
				storage, "..\\private\\student-name.png", "image/png", imageBytes("png"));

		assertEquals(UUID.fromString(stored.storageFilename()).toString(), stored.storageFilename());
		assertNotEquals("..\\private\\student-name.png", stored.storageFilename());
		assertEquals(stored.path().getFileName().toString(), stored.storageFilename());
	}

	@Test
	void rejectsUseByAnotherOwnerAndExpiresStagedTokens() throws IOException {
		MutableClock clock = new MutableClock(Instant.parse("2026-12-11T00:00:00Z"));
		ComplaintImageStorageService storage = new ComplaintImageStorageService(
				temporaryDirectory.resolve("private"), Duration.ofMinutes(5), clock);
		String token = storage.stage(file("evidence.png", "image/png", imageBytes("png")), 10L);

		assertThrows(ComplaintImageStorageService.StagedImageException.class,
				() -> storage.consumeAndStore(token, 11L));
		assertTrue(countFiles(storage.getStorageDirectory().resolve(".staging")) == 1);

		clock.advance(Duration.ofMinutes(6));
		assertThrows(ComplaintImageStorageService.StagedImageException.class,
				() -> storage.consumeAndStore(token, 10L));
		assertEquals(0, countFiles(storage.getStorageDirectory().resolve(".staging")));
	}

	@Test
	void stagingTokensAreOpaqueAndUnpredictable() throws IOException {
		ComplaintImageStorageService storage = createStorage(Clock.systemUTC());
		MockMultipartFile upload = file("evidence.png", "image/png", imageBytes("png"));

		String firstToken = storage.stage(upload, 10L);
		String secondToken = storage.stage(upload, 10L);

		assertEquals(43, firstToken.length());
		assertTrue(firstToken.matches("[A-Za-z0-9_-]+"));
		assertNotEquals(firstToken, secondToken);
		storage.discardStaged(firstToken, 10L);
		storage.discardStaged(secondToken, 10L);
	}

	@Test
	void cancellingAStagedUploadDeletesItsTemporaryFile() throws IOException {
		ComplaintImageStorageService storage = createStorage(Clock.systemUTC());
		String token = storage.stage(file("evidence.png", "image/png", imageBytes("png")), 10L);
		Path stagingDirectory = storage.getStorageDirectory().resolve(".staging");

		storage.discardStaged(token, 10L);

		assertEquals(0, countFiles(stagingDirectory));
		assertFalse(storage.getStorageDirectory().resolve(token).toFile().exists());
	}

	@Test
	void refusesAStorageDirectoryUnderPublicStaticResources() {
		Path publicDirectory = Path.of("src", "main", "resources", "static", "complaints");

		assertThrows(IllegalArgumentException.class,
				() -> new ComplaintImageStorageService(publicDirectory, Duration.ofMinutes(5), Clock.systemUTC()));
	}

	private ComplaintImageStorageService createStorage(Clock clock) {
		return new ComplaintImageStorageService(
				temporaryDirectory.resolve("private"), Duration.ofMinutes(15), clock);
	}

	private ComplaintImageStorageService.StoredImage stageAndStore(
			ComplaintImageStorageService storage, String filename, String contentType, byte[] contents) {
		String token = storage.stage(file(filename, contentType, contents), 10L);
		return storage.consumeAndStore(token, 10L);
	}

	private MockMultipartFile file(String filename, String contentType, byte[] contents) {
		return new MockMultipartFile("image", filename, contentType, contents);
	}

	private byte[] imageBytes(String format) throws IOException {
		BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		if (!ImageIO.write(image, format, output)) {
			throw new IOException("No image writer for " + format);
		}
		return output.toByteArray();
	}

	private long countFiles(Path directory) throws IOException {
		if (!Files.exists(directory)) {
			return 0;
		}
		try (Stream<Path> paths = Files.list(directory)) {
			return paths.count();
		}
	}

	private static class MutableClock extends Clock {
		private Instant currentInstant;

		private MutableClock(Instant currentInstant) {
			this.currentInstant = currentInstant;
		}

		private void advance(Duration duration) {
			currentInstant = currentInstant.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneId.of("UTC");
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return currentInstant;
		}
	}
}
