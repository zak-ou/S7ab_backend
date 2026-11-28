package ma.s7hab.backend.matching;

import java.util.stream.IntStream;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.matching.weights")
record MatchingWeights(int budget, int availability, int lifestyle, int neighborhood) {

    MatchingWeights {
        if (IntStream.of(budget, availability, lifestyle, neighborhood).anyMatch(weight -> weight < 0 || weight > 100)
                || budget + availability + lifestyle + neighborhood != 100) {
            throw new IllegalArgumentException("Matching weights must each be between 0 and 100 and total 100.");
        }
    }
}
