package ma.s7hab.backend.listing;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

@Component
class LocalListingImageStorage implements ListingImageStorage {

    private static final Pattern KEY = Pattern.compile("[0-9a-f-]{36}\\.(jpg|png)");

    private final Path root;

    LocalListingImageStorage(@Value("${app.listings.storage-root}") String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    @Override
    public void store(String key, byte[] content) throws IOException {
        Path destination = path(key).orElseThrow(() -> new IllegalArgumentException("Invalid listing image key."));
        Files.createDirectories(root);
        Path temporary = Files.createTempFile(root, ".upload-", ".tmp");
        try {
            Files.write(temporary, content);
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, destination);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @Override
    public Optional<Resource> find(String key) {
        return path(key).filter(file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                .map(FileSystemResource::new);
    }

    @Override
    public void delete(String key) throws IOException {
        var file = path(key);
        if (file.isPresent()) {
            Files.deleteIfExists(file.get());
        }
    }

    private Optional<Path> path(String key) {
        return KEY.matcher(key).matches() ? Optional.of(root.resolve(key)) : Optional.empty();
    }
}
