package ma.s7hab.backend.verification;

import java.util.Locale;

import ma.s7hab.backend.common.storage.ImageUploadDecoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
class VerificationFileValidator {

    private final ImageUploadDecoder decoder;

    VerificationFileValidator(@Value("${app.verification.document-max-size}") String size) {
        decoder = new ImageUploadDecoder(size);
    }

    ValidatedDocument validate(MultipartFile upload) {
        if (upload.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A document file is required.");
        }
        String filename = upload.getOriginalFilename();
        String suffix = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        String expected = suffix.endsWith(".png") ? "image/png"
                : suffix.endsWith(".jpg") || suffix.endsWith(".jpeg") ? "image/jpeg" : null;
        if (expected == null || !expected.equalsIgnoreCase(upload.getContentType())) {
            throw unsupported();
        }

        var image = decoder.decode(upload);
        String detectedType = image.extension().equals("png") ? "image/png" : "image/jpeg";
        if (!detectedType.equals(expected)) {
            throw unsupported();
        }
        return new ValidatedDocument(image.extension(), detectedType, image.content());
    }

    private static ResponseStatusException unsupported() {
        return new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Upload a JPEG or PNG whose extension, MIME type, and content agree.");
    }

    record ValidatedDocument(String extension, String contentType, byte[] bytes) {
    }
}
