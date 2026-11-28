package ma.s7hab.backend.matching;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MatchingWeights.class)
class MatchingConfiguration {

    @Bean
    MatchingScoreCalculator matchingScoreCalculator(MatchingWeights weights) {
        return new MatchingScoreCalculator(weights);
    }
}
