package ma.s7hab.backend.listing;

import ma.s7hab.backend.common.storage.ImageUploadDecoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
class ListingImageDecoder {

    private final ImageUploadDecoder decoder;

    ListingImageDecoder(@Value("${app.listings.image-max-size}") String size) {
        decoder = new ImageUploadDecoder(size);
    }

    ImageUploadDecoder.Image decode(MultipartFile upload) {
        return decoder.decode(upload);
    }
}
