package com.collegecomplaint.system.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.collegecomplaint.system.entity.ComplaintImage;

@Service
public class ComplaintImageStorageService {

	private static final Logger LOGGER = LoggerFactory.getLogger(ComplaintImageStorageService.class);
	private static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024 * 1024;
	private static final long MAX_IMAGE_PIXELS = 25_000_000L;
	private static final Duration STAGING_LIFETIME = Duration.ofMinutes(15);
	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private final Path storageDirectory;
	private final Path stagingDirectory;
	private final Clock clock;
	private final Map<String, StagedUpload> stagedUploads = new ConcurrentHashMap<>();

	@Autowired
	public ComplaintImageStorageService(
			@Value("${complaint.images.directory}") String storageDirectory) {
		this(Path.of(storageDirectory), STAGING_LIFETIME, Clock.systemUTC());
	}

	ComplaintImageStorageService(Path storageDirectory, Duration stagingLifetime, Clock clock) {
		this.storageDirectory = storageDirectory.toAbsolutePath().normalize();
		this.stagingDirectory = this.storageDirectory.resolve(".staging");
		this.clock = clock;
		if (stagingLifetime.isZero() || stagingLifetime.isNegative()) {
			throw new IllegalArgumentException("The image staging lifetime must be positive.");
		}
		this.stagingLifetime = stagingLifetime;
		validatePrivateDirectory();
	}

	private final Duration stagingLifetime;

	public Path getStorageDirectory() {
		return storageDirectory;
	}

	public String stage(MultipartFile upload, Long ownerId) {
		if (ownerId == null) {
			throw new IllegalArgumentException("An owner is required for a staged image.");
		}
		purgeExpiredUploads(null);
		byte[] contents = readAndValidate(upload);
		DetectedImage detectedImage = detectImage(contents);

		try {
			Files.createDirectories(stagingDirectory);
			Path stagedPath = Files.createTempFile(stagingDirectory, "upload-", ".tmp");
			try {
				Files.write(stagedPath, contents);
			} catch (IOException exception) {
				deleteAfterFailure(stagedPath, "Could not remove an incomplete staged image.");
				throw new ImageStorageException("The image could not be staged safely.", exception);
			}

			String token = createToken();
			StagedUpload stagedUpload = new StagedUpload(
					stagedPath, ownerId, detectedImage.mediaType(), contents.length,
					clock.instant().plus(stagingLifetime));
			stagedUploads.put(token, stagedUpload);
			return token;
		} catch (IOException exception) {
			throw new ImageStorageException("The image could not be staged safely.", exception);
		}
	}

	public void assertStaged(String token, Long ownerId) {
		requireStaged(token, ownerId);
		purgeExpiredUploads(token);
	}

	public void discardStaged(String token, Long ownerId) {
		if (token == null || token.isBlank()) {
			return;
		}
		StagedUpload stagedUpload = stagedUploads.get(token);
		if (stagedUpload == null) {
			return;
		}
		if (!stagedUpload.ownerId().equals(ownerId)) {
			throw invalidStagedImage();
		}
		synchronized (stagedUpload) {
			if (stagedUploads.remove(token, stagedUpload)) {
				deleteStagedFile(stagedUpload.path(), true);
			}
		}
	}

	public StoredImage consumeAndStore(String token, Long ownerId) {
		StagedUpload stagedUpload = requireStaged(token, ownerId);
		synchronized (stagedUpload) {
			if (stagedUploads.get(token) != stagedUpload) {
				throw invalidStagedImage();
			}
			if (!stagedUpload.expiresAt().isAfter(clock.instant())) {
				stagedUploads.remove(token, stagedUpload);
				deleteStagedFile(stagedUpload.path(), false);
				throw expiredStagedImage();
			}

			String storageFilename = generateStorageFilename();
			Path storedPath = storageDirectory.resolve(storageFilename).normalize();
			if (!storedPath.getParent().equals(storageDirectory)) {
				throw new ImageStorageException("The image storage path is invalid.");
			}
			try {
				Files.createDirectories(storageDirectory);
				try {
					Files.move(stagedUpload.path(), storedPath, StandardCopyOption.ATOMIC_MOVE);
				} catch (AtomicMoveNotSupportedException exception) {
					Files.move(stagedUpload.path(), storedPath);
				}
				stagedUploads.remove(token, stagedUpload);
				return new StoredImage(
						storedPath, storageFilename, stagedUpload.mediaType(), stagedUpload.fileSize());
			} catch (IOException exception) {
				throw new ImageStorageException("The image could not be stored safely.", exception);
			}
		}
	}

	public String generateStorageFilename() {
		return UUID.randomUUID().toString();
	}

	public void deleteStoredFile(StoredImage storedImage) {
		deleteAfterFailure(storedImage.path(), "Could not remove an uncommitted complaint image.");
	}

	public Optional<byte[]> readStoredImage(ComplaintImage image) {
		if (image == null || image.getFileSize() < 1 || image.getFileSize() > MAX_IMAGE_SIZE_BYTES
				|| !isGeneratedFilename(image.getStorageFilename())) {
			return Optional.empty();
		}
		Path imagePath = storageDirectory.resolve(image.getStorageFilename()).normalize();
		if (!imagePath.getParent().equals(storageDirectory)) {
			return Optional.empty();
		}

		try {
			if (!Files.isRegularFile(imagePath, LinkOption.NOFOLLOW_LINKS)) {
				return Optional.empty();
			}
			Path realStorageDirectory = storageDirectory.toRealPath();
			Path realImagePath = imagePath.toRealPath(LinkOption.NOFOLLOW_LINKS);
			if (!realImagePath.startsWith(realStorageDirectory)
					|| !realImagePath.getParent().equals(realStorageDirectory)
					|| Files.size(realImagePath) != image.getFileSize()) {
				return Optional.empty();
			}
			return Optional.of(Files.readAllBytes(realImagePath));
		} catch (NoSuchFileException exception) {
			return Optional.empty();
		} catch (IOException exception) {
			throw new ImageStorageException("The complaint image could not be read.", exception);
		}
	}

	private StagedUpload requireStaged(String token, Long ownerId) {
		if (token == null || token.isBlank() || ownerId == null) {
			throw invalidStagedImage();
		}
		StagedUpload stagedUpload = stagedUploads.get(token);
		if (stagedUpload == null || !stagedUpload.ownerId().equals(ownerId)) {
			throw invalidStagedImage();
		}
		if (!stagedUpload.expiresAt().isAfter(clock.instant())) {
			if (stagedUploads.remove(token, stagedUpload)) {
				deleteStagedFile(stagedUpload.path(), false);
			}
			throw expiredStagedImage();
		}
		return stagedUpload;
	}

	private byte[] readAndValidate(MultipartFile upload) {
		if (upload == null || upload.isEmpty() || upload.getSize() == 0) {
			throw new InvalidImageException("Choose a non-empty image file.");
		}
		if (upload.getSize() > MAX_IMAGE_SIZE_BYTES) {
			throw new InvalidImageException("Images must be 5 MB or smaller.");
		}
		try {
			byte[] contents = upload.getBytes();
			if (contents.length == 0) {
				throw new InvalidImageException("Choose a non-empty image file.");
			}
			if (contents.length > MAX_IMAGE_SIZE_BYTES) {
				throw new InvalidImageException("Images must be 5 MB or smaller.");
			}
			return contents;
		} catch (IOException exception) {
			throw new ImageStorageException("The selected image could not be read.", exception);
		}
	}

	private DetectedImage detectImage(byte[] contents) {
		if (hasPngSignature(contents)) {
			validateWithImageReader(contents, "PNG", "PNG");
			return new DetectedImage("image/png");
		}
		if (hasJpegSignature(contents)) {
			validateWithImageReader(contents, "JPEG", "JPEG");
			return new DetectedImage("image/jpeg");
		}
		if (hasWebpSignature(contents)) {
			if (!hasValidWebpStructure(contents)) {
				throw malformedImage("WebP");
			}
			return new DetectedImage("image/webp");
		}
		throw new InvalidImageException("Choose a JPG, JPEG, PNG, or WebP image.");
	}

	private void validateWithImageReader(byte[] contents, String expectedFormat, String displayFormat) {
		try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(contents))) {
			if (input == null) {
				throw malformedImage(displayFormat);
			}
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				throw malformedImage(displayFormat);
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				if (!reader.getFormatName().equalsIgnoreCase(expectedFormat)) {
					throw malformedImage(displayFormat);
				}
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				validateDimensions(width, height);
				BufferedImage decodedImage = reader.read(0);
				if (decodedImage == null) {
					throw malformedImage(displayFormat);
				}
			} finally {
				reader.dispose();
			}
		} catch (InvalidImageException exception) {
			throw exception;
		} catch (IOException | RuntimeException exception) {
			throw new InvalidImageException("The selected file is not a valid " + displayFormat + " image.",
					exception);
		}
	}

	private boolean hasValidWebpStructure(byte[] contents) {
		if (contents.length < 20 || readUnsignedIntLittleEndian(contents, 4) != contents.length - 8L) {
			return false;
		}
		int offset = 12;
		boolean hasImageFrame = false;
		while (offset < contents.length) {
			if (contents.length - offset < 8) {
				return false;
			}
			String chunkType = new String(contents, offset, 4, java.nio.charset.StandardCharsets.US_ASCII);
			long chunkLength = readUnsignedIntLittleEndian(contents, offset + 4);
			long chunkDataStart = offset + 8L;
			long chunkDataEnd = chunkDataStart + chunkLength;
			long paddedEnd = chunkDataEnd + (chunkLength & 1);
			if (chunkDataEnd > contents.length || paddedEnd > contents.length) {
				return false;
			}
			int dataStart = (int) chunkDataStart;
			int dataLength = (int) chunkLength;

			if ("VP8 ".equals(chunkType)) {
				if (!hasValidLossyFrame(contents, dataStart, dataLength)) {
					return false;
				}
				hasImageFrame = true;
			} else if ("VP8L".equals(chunkType)) {
				if (!hasValidLosslessFrame(contents, dataStart, dataLength)) {
					return false;
				}
				hasImageFrame = true;
			} else if ("VP8X".equals(chunkType)) {
				if (!hasValidExtendedHeader(contents, dataStart, dataLength)) {
					return false;
				}
			} else if ("ANMF".equals(chunkType)) {
				if (!hasValidAnimatedFrame(contents, dataStart, dataLength)) {
					return false;
				}
				hasImageFrame = true;
			}

			if ((chunkLength & 1) != 0 && contents[(int) chunkDataEnd] != 0) {
				return false;
			}
			offset = (int) paddedEnd;
		}
		return offset == contents.length && hasImageFrame;
	}

	private boolean hasValidAnimatedFrame(byte[] contents, int dataStart, int dataLength) {
		if (dataLength < 24) {
			return false;
		}
		int offset = dataStart + 16;
		int end = dataStart + dataLength;
		while (offset < end) {
			if (end - offset < 8) {
				return false;
			}
			String chunkType = new String(contents, offset, 4, java.nio.charset.StandardCharsets.US_ASCII);
			long chunkLength = readUnsignedIntLittleEndian(contents, offset + 4);
			long chunkDataStart = offset + 8L;
			long chunkDataEnd = chunkDataStart + chunkLength;
			long paddedEnd = chunkDataEnd + (chunkLength & 1);
			if (chunkDataEnd > end || paddedEnd > end) {
				return false;
			}
			boolean validFrame = "VP8 ".equals(chunkType)
					? hasValidLossyFrame(contents, (int) chunkDataStart, (int) chunkLength)
					: "VP8L".equals(chunkType)
							&& hasValidLosslessFrame(contents, (int) chunkDataStart, (int) chunkLength);
			if (validFrame) {
				return true;
			}
			offset = (int) paddedEnd;
		}
		return false;
	}

	private boolean hasValidExtendedHeader(byte[] contents, int dataStart, int dataLength) {
		if (dataLength < 10) {
			return false;
		}
		long width = 1L + readUnsignedInt24LittleEndian(contents, dataStart + 4);
		long height = 1L + readUnsignedInt24LittleEndian(contents, dataStart + 7);
		return dimensionsWithinLimit(width, height);
	}

	private boolean hasValidLossyFrame(byte[] contents, int dataStart, int dataLength) {
		if (dataLength < 10 || (contents[dataStart] & 1) != 0
				|| (contents[dataStart + 3] & 0xff) != 0x9d
				|| (contents[dataStart + 4] & 0xff) != 0x01
				|| (contents[dataStart + 5] & 0xff) != 0x2a) {
			return false;
		}
		long width = readUnsignedShortLittleEndian(contents, dataStart + 6) & 0x3fffL;
		long height = readUnsignedShortLittleEndian(contents, dataStart + 8) & 0x3fffL;
		return dimensionsWithinLimit(width, height);
	}

	private boolean hasValidLosslessFrame(byte[] contents, int dataStart, int dataLength) {
		if (dataLength < 5 || (contents[dataStart] & 0xff) != 0x2f) {
			return false;
		}
		long width = 1L + ((contents[dataStart + 1] & 0xff)
				| ((contents[dataStart + 2] & 0x3f) << 8));
		long height = 1L + (((contents[dataStart + 2] & 0xc0) >>> 6)
				| ((contents[dataStart + 3] & 0xff) << 2)
				| ((contents[dataStart + 4] & 0x0f) << 10));
		return dimensionsWithinLimit(width, height);
	}

	private void validateDimensions(int width, int height) {
		if (width <= 0 || height <= 0 || (long) width * height > MAX_IMAGE_PIXELS) {
			throw new InvalidImageException(
					"Image dimensions are too large. Resize the image and try again.");
		}
	}

	private boolean dimensionsWithinLimit(long width, long height) {
		return width > 0 && height > 0 && width * height <= MAX_IMAGE_PIXELS;
	}

	private static boolean hasJpegSignature(byte[] contents) {
		return contents.length >= 3 && (contents[0] & 0xff) == 0xff
				&& (contents[1] & 0xff) == 0xd8 && (contents[2] & 0xff) == 0xff;
	}

	private static boolean hasPngSignature(byte[] contents) {
		byte[] signature = { (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a };
		if (contents.length < signature.length) {
			return false;
		}
		for (int index = 0; index < signature.length; index++) {
			if (contents[index] != signature[index]) {
				return false;
			}
		}
		return true;
	}

	private static boolean hasWebpSignature(byte[] contents) {
		return contents.length >= 12
				&& asciiEquals(contents, 0, "RIFF")
				&& asciiEquals(contents, 8, "WEBP");
	}

	private static boolean asciiEquals(byte[] contents, int offset, String expected) {
		for (int index = 0; index < expected.length(); index++) {
			if (contents[offset + index] != (byte) expected.charAt(index)) {
				return false;
			}
		}
		return true;
	}

	private static long readUnsignedIntLittleEndian(byte[] contents, int offset) {
		return (contents[offset] & 0xffL)
				| ((contents[offset + 1] & 0xffL) << 8)
				| ((contents[offset + 2] & 0xffL) << 16)
				| ((contents[offset + 3] & 0xffL) << 24);
	}

	private static long readUnsignedInt24LittleEndian(byte[] contents, int offset) {
		return (contents[offset] & 0xffL)
				| ((contents[offset + 1] & 0xffL) << 8)
				| ((contents[offset + 2] & 0xffL) << 16);
	}

	private static int readUnsignedShortLittleEndian(byte[] contents, int offset) {
		return (contents[offset] & 0xff) | ((contents[offset + 1] & 0xff) << 8);
	}

	private void validatePrivateDirectory() {
		Path workingDirectory = Path.of("").toAbsolutePath().normalize();
		Path[] publicDirectories = {
				workingDirectory.resolve("src/main/resources/static").normalize(),
				workingDirectory.resolve("src/main/resources/public").normalize(),
				workingDirectory.resolve("target/classes/static").normalize(),
				workingDirectory.resolve("target/classes/public").normalize()
		};
		for (Path publicDirectory : publicDirectories) {
			if (storageDirectory.startsWith(publicDirectory)) {
				throw new IllegalArgumentException("Complaint image storage must not be under a public resource directory.");
			}
		}
	}

	private void purgeExpiredUploads(String exceptToken) {
		Instant now = clock.instant();
		stagedUploads.forEach((token, stagedUpload) -> {
			if (!token.equals(exceptToken) && !stagedUpload.expiresAt().isAfter(now)) {
				synchronized (stagedUpload) {
					if (stagedUploads.remove(token, stagedUpload)) {
						deleteStagedFile(stagedUpload.path(), false);
					}
				}
			}
		});
	}

	private void deleteStagedFile(Path path, boolean reportFailure) {
		try {
			Files.deleteIfExists(path);
		} catch (IOException exception) {
			if (reportFailure) {
				LOGGER.error("Could not delete a cancelled staged complaint image.", exception);
				throw new ImageStorageException("The staged image could not be removed safely.", exception);
			}
			LOGGER.error("Could not delete an expired staged complaint image.", exception);
		}
	}

	private void deleteAfterFailure(Path path, String message) {
		try {
			Files.deleteIfExists(path);
		} catch (IOException exception) {
			LOGGER.error(message, exception);
		}
	}

	private String createToken() {
		byte[] tokenBytes = new byte[32];
		SECURE_RANDOM.nextBytes(tokenBytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
	}

	private boolean isGeneratedFilename(String filename) {
		if (filename == null) {
			return false;
		}
		try {
			return UUID.fromString(filename).toString().equals(filename);
		} catch (IllegalArgumentException exception) {
			return false;
		}
	}

	private static InvalidImageException malformedImage(String format) {
		return new InvalidImageException("The selected file is not a valid " + format + " image.");
	}

	private static StagedImageException invalidStagedImage() {
		return new StagedImageException(
				"The staged image is invalid or no longer available. Please select the image again.");
	}

	private static StagedImageException expiredStagedImage() {
		return new StagedImageException("The staged image expired. Please select the image again.");
	}

	private record DetectedImage(String mediaType) {
	}

	private record StagedUpload(
			Path path, Long ownerId, String mediaType, long fileSize, Instant expiresAt) {
	}

	public record StoredImage(Path path, String storageFilename, String mediaType, long fileSize) {
	}

	public static class InvalidImageException extends RuntimeException {
		public InvalidImageException(String message) {
			super(message);
		}

		public InvalidImageException(String message, Throwable cause) {
			super(message, cause);
		}
	}

	public static class StagedImageException extends RuntimeException {
		public StagedImageException(String message) {
			super(message);
		}
	}

	public static class ImageStorageException extends RuntimeException {
		public ImageStorageException(String message) {
			super(message);
		}

		public ImageStorageException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
