package ma.s7hab.backend.verification;

import ma.s7hab.backend.common.storage.BinaryStorage;
import ma.s7hab.backend.common.storage.LocalBinaryStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class VerificationFileConfiguration {

    @Bean("verificationStorage")
    BinaryStorage verificationStorage(@Value("${app.verification.storage-root}") String root) {
        return new LocalBinaryStorage(root);
    }
}
