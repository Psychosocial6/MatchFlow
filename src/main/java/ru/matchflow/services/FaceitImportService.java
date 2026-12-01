package ru.matchflow.services;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.repositories.TournamentMatchRepository;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

@Slf4j
@Configuration
@EnableScheduling
public class FaceitImportService {
    private final TournamentMatchRepository matches;
    private final TournamentMatchService service;
    private final RestClient client;

    public FaceitImportService(TournamentMatchRepository matches, TournamentMatchService service,
                               @Value("${matchflow.faceit.api-key}") String apiKey) {
        this.matches = matches;
        this.service = service;
        var http = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        http.setReadTimeout(Duration.ofSeconds(5));
        this.client = apiKey.isBlank() ? null : RestClient.builder()
                .baseUrl("https://open.faceit.com/data/v4").requestFactory(http)
                .defaultHeaders(headers -> headers.setBearerAuth(apiKey)).build();
    }

    @Scheduled(fixedDelayString = "${matchflow.faceit.poll-interval}")
    public void importScores() {
        if (client == null) {
            return;
        }
        for (var link : matches.activeFaceitLinks()) {
            try {
                FaceitMatch match = client.get().uri("/matches/{id}", link.faceitId())
                        .retrieve().body(FaceitMatch.class);
                if (match != null && "FINISHED".equals(match.status()) && match.results() != null
                        && match.results().score() != null) {
                    Integer first = match.results().score().get("faction1");
                    Integer second = match.results().score().get("faction2");
                    if (first != null && second != null && first >= 0 && second >= 0 && !first.equals(second)) {
                        service.importFaceit(link, first, second);
                    }
                }
            } catch (RestClientException | ResponseStatusException failure) {
                log.warn("Could not import FACEIT result for match {} ({})", link.matchId(),
                        failure.getClass().getSimpleName());
            }
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record FaceitMatch(String status, Results results) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Results(Map<String, Integer> score) {}
}
