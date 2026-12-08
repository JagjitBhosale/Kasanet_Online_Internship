package com.onlineinternshipin.service;

import com.onlineinternshipin.model.StoredTestMedia;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.servlet.ServletContext;
import javax.servlet.http.Part;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;
import java.util.UUID;

public class TestMediaStorageService {
    public static final long MAX_IMAGE_BYTES = 5 * 1024 * 1024L;
    private static final long MAX_IMAGE_PIXELS = 24_000_000L;
    private static final int MAX_IMAGE_DIMENSION = 8_000;
    private static final String STORAGE_PREFIX = "uploads/test-series/";

    public StoredTestMedia store(Part part, ServletContext context) throws IOException {
        if (part == null || part.getSize() <= 0) {
            throw new IllegalArgumentException("Select an image file.");
        }
        if (part.getSize() > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("Question images must be 5 MB or smaller.");
        }
        byte[] bytes;
        try (InputStream input = part.getInputStream()) {
            bytes = readLimited(input, MAX_IMAGE_BYTES);
        }
        return store(bytes, context);
    }

    public StoredTestMedia store(byte[] bytes, ServletContext context) throws IOException {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("The selected image is empty.");
        }
        if (bytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("Question images must be 5 MB or smaller.");
        }
        ImageType imageType = detectImageType(bytes);
        validateImageDimensions(bytes);
        Path uploadRoot = resolveUploadRoot(context);
        Files.createDirectories(uploadRoot);

        String fileName = UUID.randomUUID().toString().replace("-", "") + imageType.extension;
        Path target = uploadRoot.resolve(fileName).normalize();
        if (!target.getParent().equals(uploadRoot)) {
            throw new IOException("The question image path is invalid.");
        }
        Files.write(target, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        String storageKey = STORAGE_PREFIX + fileName;
        return new StoredTestMedia(storageKey, imageType.mimeType, bytes.length,
                sha256(bytes), target.toFile());
    }

    public void deleteUncommitted(StoredTestMedia media) throws IOException {
        if (media == null || media.getFile() == null) {
            return;
        }
        Path file = media.getFile().toPath().toAbsolutePath().normalize();
        if (!file.getFileName().toString().matches("[a-f0-9]{32}\\.(png|jpg|gif)")) {
            throw new IOException("Refusing to delete an unexpected question-media path.");
        }
        Files.deleteIfExists(file);
    }

    public Path resolveStoredPath(ServletContext context, String storageKey) throws IOException {
        if (storageKey == null || !storageKey.startsWith(STORAGE_PREFIX)
                || storageKey.length() > STORAGE_PREFIX.length() + 40
                || !storageKey.substring(STORAGE_PREFIX.length())
                .matches("[a-f0-9]{32}\\.(png|jpg|gif)")) {
            throw new IOException("The question media reference is invalid.");
        }
        Path root = resolveUploadRoot(context);
        Path resolved = root.resolve(storageKey.substring(STORAGE_PREFIX.length())).normalize();
        if (!resolved.getParent().equals(root)) {
            throw new IOException("The question media reference is invalid.");
        }
        return resolved;
    }

    private Path resolveUploadRoot(ServletContext context) throws IOException {
        String uploadRoot = context.getInitParameter("testMediaStorageRoot");
        if (uploadRoot == null || uploadRoot.trim().isEmpty()) {
            uploadRoot = System.getProperty("onlineinternship.testMediaRoot");
        }
        if (uploadRoot == null || uploadRoot.trim().isEmpty()) {
            uploadRoot = System.getenv("ONLINEINTERNSHIP_TEST_MEDIA_ROOT");
        }
        Path root;
        if (uploadRoot == null || uploadRoot.trim().isEmpty()) {
            String userHome = System.getProperty("user.home");
            if (userHome == null || userHome.trim().isEmpty()) {
                throw new IOException("Question image storage is unavailable in this deployment.");
            }
            root = Paths.get(userHome, ".onlineinternship", "test-series")
                    .toAbsolutePath().normalize();
        } else {
            root = Paths.get(uploadRoot.trim()).toAbsolutePath().normalize();
        }

        String webRootPath = context.getRealPath("/");
        if (webRootPath != null) {
            Path webRoot = Paths.get(webRootPath).toAbsolutePath().normalize();
            if (root.startsWith(webRoot)) {
                throw new IOException("Question image storage must be outside the public web root.");
            }
        }
        return root;
    }

    private byte[] readLimited(InputStream input, long limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > limit) {
                throw new IllegalArgumentException("Question images must be 5 MB or smaller.");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private ImageType detectImageType(byte[] bytes) throws IOException {
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 0x50
                && bytes[2] == 0x4e && bytes[3] == 0x47) {
            return new ImageType(".png", "image/png");
        }
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) {
            return new ImageType(".jpg", "image/jpeg");
        }
        if (bytes.length >= 6 && bytes[0] == 'G' && bytes[1] == 'I'
                && bytes[2] == 'F' && bytes[3] == '8') {
            return new ImageType(".gif", "image/gif");
        }
        throw new IllegalArgumentException("Only PNG, JPEG, and GIF question images are supported.");
    }

    private void validateImageDimensions(byte[] bytes) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) {
                throw new IllegalArgumentException("The uploaded file is not a supported image.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("The uploaded file is not a supported image.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_IMAGE_DIMENSION
                        || height > MAX_IMAGE_DIMENSION || (long) width * height > MAX_IMAGE_PIXELS) {
                    throw new IllegalArgumentException("Question images must be no larger than 8,000 pixels per side or 24 megapixels.");
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new IllegalArgumentException("The uploaded file is not a supported image.");
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private String sha256(byte[] bytes) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                result.append(String.format("%02x", value & 0xff));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IOException("SHA-256 is not available for question media.", ex);
        }
    }

    private static final class ImageType {
        private final String extension;
        private final String mimeType;

        private ImageType(String extension, String mimeType) {
            this.extension = extension;
            this.mimeType = mimeType;
        }
    }
}
