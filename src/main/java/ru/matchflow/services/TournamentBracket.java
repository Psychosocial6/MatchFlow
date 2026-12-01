package ru.matchflow.services;

import ru.matchflow.dto.StandingResponse;
import ru.matchflow.entities.Tournament;
import ru.matchflow.entities.TournamentMatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class TournamentBracket {
    private TournamentBracket() {}

    record Pair(int round, String stage, int first, Integer second) {}

    static List<Pair> roundRobin(List<Integer> participants) {
        List<Integer> rotation = new ArrayList<>(participants);
        if (rotation.size() % 2 == 1) rotation.add(null);
        List<Pair> result = new ArrayList<>();
        for (int round = 1; round < rotation.size(); round++) {
            for (int index = 0; index < rotation.size() / 2; index++) {
                Integer first = rotation.get(index);
                Integer second = rotation.get(rotation.size() - index - 1);
                if (first != null && second != null) result.add(new Pair(round, "ROUND_ROBIN", first, second));
            }
            rotation.add(1, rotation.remove(rotation.size() - 1));
        }
        return result;
    }

    static List<Pair> nextRound(Tournament.Format format, List<Integer> participants, List<TournamentMatch> history) {
        if (format != Tournament.Format.DOUBLE_ELIMINATION && format != Tournament.Format.SWISS) return List.of();
        int lastRound = history.stream().mapToInt(TournamentMatch::round).max().orElse(0);
        List<Standing> ranked = rankings(participants, history);
        int nextRound = lastRound + 1;
        if (format == Tournament.Format.SWISS) {
            int rounds = Integer.SIZE - Integer.numberOfLeadingZeros(participants.size() - 1);
            return nextRound > rounds ? List.of() : pair(ranked, nextRound, "SWISS");
        }

        List<Standing> upper = ranked.stream().filter(player -> player.losses == 0).toList();
        List<Standing> lower = ranked.stream().filter(player -> player.losses == 1).toList();
        if (upper.size() + lower.size() < 2) return List.of();
        if (upper.size() == 1 && lower.size() == 1) {
            return List.of(new Pair(nextRound, "FINAL", upper.get(0).id, lower.get(0).id));
        }

        List<Pair> result = new ArrayList<>(pair(upper, nextRound, upper.size() == 2 && lower.isEmpty()
                && lastRound > 0 ? "FINAL" : "UPPER"));
        result.addAll(pair(lower, nextRound, lower.size() == 2 && upper.isEmpty() ? "FINAL" : "LOWER"));
        return result;
    }

    static List<StandingResponse> standings(Map<Integer, String> participants, List<TournamentMatch> matches,
                                            Tournament.Format format) {
        List<Standing> ranked = rankings(new ArrayList<>(participants.keySet()), matches);
        if (format == Tournament.Format.SINGLE_ELIMINATION || format == Tournament.Format.DOUBLE_ELIMINATION) {
            int eliminationLosses = format == Tournament.Format.SINGLE_ELIMINATION ? 1 : 2;
            ranked.sort(Comparator.comparingInt((Standing standing) -> standing.losses >= eliminationLosses
                            ? standing.lastLoss : Integer.MAX_VALUE).reversed());
        }
        List<StandingResponse> results = new ArrayList<>();
        for (int index = 0; index < ranked.size(); index++) {
            Standing player = ranked.get(index);
            results.add(new StandingResponse(index + 1, player.id, participants.get(player.id),
                    player.wins, player.draws, player.losses, player.points()));
        }
        return results;
    }

    private static List<Pair> pair(List<Standing> players, int round, String stage) {
        if (players.size() < 2) return List.of();
        List<Standing> available = new ArrayList<>(players);
        List<Pair> result = new ArrayList<>();
        if (available.size() % 2 != 0) {
            Standing bye = Collections.min(available, Comparator.comparingInt((Standing player) -> player.byes)
                    .thenComparing(Comparator.comparingInt(Standing::points)));
            available.remove(bye);
            result.add(new Pair(round, stage, bye.id, null));
        }
        while (!available.isEmpty()) {
            Standing first = available.remove(0);
            Standing second = Collections.min(available,
                    Comparator.comparingInt(candidate -> Collections.frequency(first.opponents, candidate.id)));
            available.remove(second);
            result.add(new Pair(round, stage, first.id, second.id));
        }
        return result;
    }

    private static List<Standing> rankings(List<Integer> participants, List<TournamentMatch> history) {
        Map<Integer, Standing> byId = new HashMap<>();
        List<Standing> players = participants.stream().map(Standing::new).toList();
        for (Standing player : players) byId.put(player.id, player);
        for (TournamentMatch match : history) {
            if (match.status() != TournamentMatch.Status.FINISHED) continue;
            Standing first = byId.get(match.first());
            Standing second = byId.get(match.second());
            if (match.bye()) {
                Standing player = byId.get(match.winner());
                if (player != null) {
                    player.byes++;
                    if ("SWISS".equals(match.stage())) player.byePoints += 3;
                }
            } else if (first != null && second != null) {
                first.opponents.add(second.id);
                second.opponents.add(first.id);
                long difference = (long) Objects.requireNonNullElse(match.score1(), 0) - Objects.requireNonNullElse(match.score2(), 0);
                first.difference += difference;
                second.difference -= difference;
                if (match.winner() == null) {
                    first.draws++;
                    second.draws++;
                } else {
                    Standing winner = match.winner() == first.id ? first : second;
                    Standing loser = winner == first ? second : first;
                    winner.wins++;
                    loser.losses++;
                    loser.lastLoss = Math.max(loser.lastLoss, match.round());
                }
            }
        }
        if (history.isEmpty()) return new ArrayList<>(players);
        return new ArrayList<>(players.stream().sorted(Comparator.comparingInt(Standing::points).reversed()
                .thenComparing(Comparator.comparingInt((Standing player) -> player.opponents.stream()
                        .mapToInt(opponent -> byId.get(opponent).points()).sum()).reversed())
                .thenComparing(Comparator.comparingLong((Standing player) -> player.difference).reversed())
                .thenComparingInt(player -> player.id)).toList());
    }

    private static final class Standing {
        private final int id;
        private final List<Integer> opponents = new ArrayList<>();
        private int wins;
        private int draws;
        private int losses;
        private int lastLoss;
        private int byes;
        private int byePoints;
        private long difference;

        Standing(int id) { this.id = id; }
        int points() { return 3 * wins + draws + byePoints; }
    }
}
