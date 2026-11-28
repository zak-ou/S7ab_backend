package ma.s7hab.backend.listing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
class ListingImageDecoder {

    private static final long MAX_PIXELS = 12_000_000;
    private static final int MAX_DIMENSION = 6000;

    private final long maxBytes;

    ListingImageDecoder(@Value("${app.listings.image-max-size}") String size) {
        this.maxBytes = DataSize.parse(size).toBytes();
        if (maxBytes < 1 || maxBytes > DataSize.ofMegabytes(20).toBytes()) {
            throw new IllegalArgumentException("Listing image size limit must be positive and at most 20MB.");
        }
    }

    Image decode(MultipartFile upload) {
        if (upload.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An image file is required.");
        }
        if (upload.getSize() > maxBytes) {
            throw tooLarge();
        }
        try (var input = upload.getInputStream(); var imageInput = new MemoryCacheImageInputStream(input)) {
            var readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw unsupportedImage();
            }
            var reader = readers.next();
            try {
                String extension = switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
                    case "jpeg" -> "jpg";
                    case "png" -> "png";
                    default -> throw unsupportedImage();
                };
                reader.setInput(imageInput, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION
                        || (long) width * height > MAX_PIXELS) {
                    throw tooLarge();
                }
                // Re-encode only pixels, so EXIF metadata and trailing uploaded content are never served.
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(reader.read(0), extension, output)) {
                    throw unsupportedImage();
                }
                if (output.size() > maxBytes) {
                    throw tooLarge();
                }
                return new Image(extension, output.toByteArray());
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException invalidImage) {
            throw unsupportedImage();
        }
    }

    private static ResponseStatusException unsupportedImage() {
        return new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Upload a valid JPEG or PNG image.");
    }

    private static ResponseStatusException tooLarge() {
        return new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The image exceeds the size or dimension limit.");
    }

    record Image(String extension, byte[] content) {
    }
}
