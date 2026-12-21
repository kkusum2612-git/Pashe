package com.pashe.app.medicine.shared;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;

public final class MedicineImageUpload {
    private static final long MAX_BYTES = 4 * 1024 * 1024;
    private static final long MAX_PIXELS = 16_000_000;

    private MedicineImageUpload() {}

    public record Image(byte[] bytes, String contentType) {}

    public static Image read(MultipartFile file) throws IOException {
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Image exceeds 4 MB");
        }

        byte[] bytes = file.getBytes();
        try (var stream = new MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (readers.hasNext()) {
                var reader = readers.next();
                try {
                    reader.setInput(stream);
                    String type = switch (reader.getFormatName().toLowerCase(java.util.Locale.ROOT)) {
                        case "jpeg" -> "image/jpeg";
                        case "png" -> "image/png";
                        default -> null;
                    };
                    if (type != null && (long) reader.getWidth(0) * reader.getHeight(0) <= MAX_PIXELS
                            && reader.read(0) != null) {
                        return new Image(bytes, type);
                    }
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image could not be read", ex);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a JPEG or PNG image");
    }
}
