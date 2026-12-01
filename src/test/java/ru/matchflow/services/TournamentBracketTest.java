package ru.matchflow.services;

import org.junit.jupiter.api.Test;
import ru.matchflow.entities.Tournament;
import ru.matchflow.entities.TournamentMatch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TournamentBracketTest {
    private static final List<Integer> PLAYERS = List.of(1, 2, 3, 4, 5);

    @Test
    void roundRobinPairsEveryParticipantExactlyOnceWithEachOpponent() {
        var fixtures = TournamentBracket.roundRobin(PLAYERS);
        Set<Set<Integer>> pairs = new HashSet<>();
        Map<Integer, Set<Integer>> rounds = new LinkedHashMap<>();
        assertEquals(10, fixtures.size());
        for (var fixture : fixtures) {
            assertTrue(pairs.add(Set.of(fixture.first(), fixture.second())));
            Set<Integer> round = rounds.computeIfAbsent(fixture.round(), ignored -> new HashSet<>());
            assertTrue(round.add(fixture.first()));
            assertTrue(round.add(fixture.second()));
        }
        assertEquals(5, rounds.size());
    }

    @Test
    void doubleEliminationRequiresTwoLossesAndCanRepeatTheFinal() {
        var format = Tournament.Format.DOUBLE_ELIMINATION;
        var players = List.of(1, 2);
        var first = TournamentBracket.nextRound(format, players, List.of()).get(0);
        List<TournamentMatch> history = new ArrayList<>();
        history.add(finish(first, 1));
        var finalRound = TournamentBracket.nextRound(format, players, history).get(0);
        assertEquals("FINAL", finalRound.stage());
        history.add(finish(finalRound, 2));
        var decider = TournamentBracket.nextRound(format, players, history).get(0);
        history.add(finish(decider, 2));
        assertTrue(TournamentBracket.nextRound(format, players, history).isEmpty());
        var results = TournamentBracket.standings(Map.of(1, "First", 2, "Second"), history, format);
        assertEquals(2, results.get(0).participantId());
        assertEquals(2, results.get(1).losses());
    }

    @Test
    void swissUsesThreeRoundsForFivePlayersAndDoesNotRepeatByes() {
        var format = Tournament.Format.SWISS;
        List<TournamentMatch> history = new ArrayList<>();
        Set<Integer> byes = new HashSet<>();
        for (int round = 1; round <= 3; round++) {
            var fixtures = TournamentBracket.nextRound(format, PLAYERS, history);
            assertEquals(3, fixtures.size());
            for (var fixture : fixtures) {
                assertEquals(round, fixture.round());
                if (fixture.second() == null) assertTrue(byes.add(fixture.first()));
                history.add(finish(fixture, fixture.first()));
            }
        }
        assertEquals(3, byes.size());
        assertTrue(TournamentBracket.nextRound(format, PLAYERS, history).isEmpty());
    }

    @Test
    void standingsAwardAPointForADraw() {
        var fixtures = TournamentBracket.roundRobin(List.of(1, 2));
        var results = TournamentBracket.standings(Map.of(1, "First", 2, "Second"),
                List.of(finish(fixtures.get(0), null)), Tournament.Format.ROUND_ROBIN);
        assertEquals(List.of(1, 1), results.stream().map(result -> result.points()).toList());
        assertEquals(List.of(1, 1), results.stream().map(result -> result.draws()).toList());
    }

    private static TournamentMatch finish(TournamentBracket.Pair pair, Integer winner) {
        boolean bye = pair.second() == null;
        return new TournamentMatch(1, pair.first(), pair.second(), winner,
                bye ? null : winner == null || winner == pair.first() ? 1 : 0,
                bye ? null : winner == null || winner.equals(pair.second()) ? 1 : 0,
                pair.stage(), pair.round(), TournamentMatch.Status.FINISHED, null, null, null, null, bye);
    }
}
