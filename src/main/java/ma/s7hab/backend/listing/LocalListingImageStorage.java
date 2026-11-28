package ma.s7hab.backend.listing;

import ma.s7hab.backend.common.storage.LocalBinaryStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class LocalListingImageStorage extends LocalBinaryStorage implements ListingImageStorage {

    LocalListingImageStorage(@Value("${app.listings.storage-root}") String root) {
        super(root);
    }
}
