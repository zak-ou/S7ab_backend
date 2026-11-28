package ma.s7hab.backend.common.storage;

import java.io.IOException;
import java.util.Optional;

import org.springframework.core.io.Resource;

public interface BinaryStorage {

    void store(String key, byte[] content) throws IOException;

    Optional<Resource> find(String key);

    void delete(String key) throws IOException;
}
