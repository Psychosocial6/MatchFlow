package ru.matchflow.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class TournamentConfig {
    @Bean
    Clock tournamentClock(@Value("${matchflow.tournaments.time-zone:Europe/Moscow}") String timeZone) {
        return Clock.system(ZoneId.of(timeZone));
    }
}
