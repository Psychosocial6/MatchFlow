package ru.matchflow.services;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.dto.FaceitMatchRequest;
import ru.matchflow.dto.FirstRoundRequest;
import ru.matchflow.dto.MatchResponse;
import ru.matchflow.dto.MatchScoreRequest;
import ru.matchflow.dto.StandingResponse;
import ru.matchflow.dto.TechnicalLossRequest;
import ru.matchflow.entities.Tournament;
import ru.matchflow.entities.TournamentMatch;
import ru.matchflow.events.MatchChanged;
import ru.matchflow.repositories.TournamentMatchRepository;
import ru.matchflow.repositories.TournamentRepository;
import ru.matchflow.validators.TournamentManagementValidator;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class TournamentMatchService {
    private final TournamentRepository tournaments;
    private final TournamentMatchRepository matches;
    private final TournamentManagementValidator validator;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public List<MatchResponse> list(int tournamentId) {
        tournament(tournamentId, false);
        Map<Integer, String> names = matches.participants(tournamentId);
        Map<Integer, String> reasons = matches.technicalReasons(tournamentId);
        return matches.findAll(tournamentId).stream().map(match ->
                new MatchResponse(match, name(names, match.first()), name(names, match.second()),
                        name(names, match.winner()), reasons.get(match.id()))).toList();
    }

    @Transactional(readOnly = true)
    public List<StandingResponse> standings(int tournamentId) {
        Tournament tournament = tournament(tournamentId, false);
        return standings(tournament);
    }

    @Transactional
    public void generate(Tournament tournament) {
        if (matches.findAll(tournament.getId()).isEmpty()) {
            generate(tournament, List.copyOf(matches.participants(tournament.getId()).keySet()));
        }
    }

    @Transactional
    public void finish(Tournament tournament) {
        List<TournamentMatch> played = matches.findAll(tournament.getId());
        if (played.isEmpty() || played.stream().anyMatch(match -> match.status() != TournamentMatch.Status.FINISHED)) {
            throw conflict("Finish every scheduled match before closing the tournament");
        }
        List<Integer> participants = List.copyOf(matches.participants(tournament.getId()).keySet());
        if (!TournamentBracket.nextRound(tournament.getFormat(), participants, played).isEmpty()) {
            throw conflict("Finish the remaining rounds");
        }
        matches.storeStandings(tournament.getId(), standings(tournament));
        changed(tournament);
    }

    @Transactional
    public void reseed(int actor, int tournamentId, FirstRoundRequest request) {
        Tournament tournament = activeTournament(actor, tournamentId);
        List<TournamentMatch> scheduled = matches.findAll(tournamentId);
        if (scheduled.stream().anyMatch(match -> !match.bye() && match.status() != TournamentMatch.Status.SCHEDULED)) {
            throw conflict("The first round can be edited before play starts");
        }
        List<Integer> order = request.participantOrder();
        if (order.size() != new HashSet<>(order).size()
                || !matches.participants(tournamentId).keySet().equals(new HashSet<>(order))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide every approved participant exactly once");
        }
        matches.clearUnplayed(tournamentId);
        generate(tournament, order);
    }

    @Transactional
    public void score(int actor, int tournamentId, int matchId, MatchScoreRequest request) {
        Tournament tournament = activeTournament(actor, tournamentId);
        applyScore(tournament, playable(tournamentId, matchId), request.score1(), request.score2(), request.finished());
    }

    @Transactional
    public void technicalLoss(int actor, int tournamentId, int matchId, TechnicalLossRequest request) {
        Tournament tournament = activeTournament(actor, tournamentId);
        TournamentMatch match = playable(tournamentId, matchId);
        matches.recordTechnicalLoss(tournamentId, matchId, actor, request.reason().strip());
        applyScore(tournament, match, request.loserSlot() == 1 ? 0 : 1, request.loserSlot() == 2 ? 0 : 1, true);
    }

    @Transactional
    public void linkFaceit(int actor, int tournamentId, int matchId, FaceitMatchRequest request) {
        Tournament tournament = activeTournament(actor, tournamentId);
        playable(tournamentId, matchId);
        if (!tournament.getSport().isSupportsFaceit()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This discipline does not support FACEIT");
        }
        matches.linkFaceit(matchId, request.matchId(), request.faction1Slot());
        changed(tournament);
    }

    @Transactional
    public void importFaceit(TournamentMatchRepository.FaceitLink link, int faction1, int faction2) {
        Tournament tournament = tournament(link.tournamentId(), true);
        if (tournament.getStatus() != Tournament.Status.ONGOING) return;
        TournamentMatch stored = matches.find(link.tournamentId(), link.matchId()).orElse(null);
        if (stored == null || !Objects.equals(stored.faceitId(), link.faceitId())
                || !Objects.equals(stored.faceitFaction1Slot(), link.faction1Slot())
                || stored.status() == TournamentMatch.Status.FINISHED) return;
        applyScore(tournament, playable(link.tournamentId(), link.matchId()),
                link.faction1Slot() == 1 ? faction1 : faction2, link.faction1Slot() == 2 ? faction1 : faction2, true);
    }

    private void applyScore(Tournament tournament, TournamentMatch match, int first, int second, boolean finished) {
        boolean knockout = tournament.getFormat() == Tournament.Format.SINGLE_ELIMINATION
                || tournament.getFormat() == Tournament.Format.DOUBLE_ELIMINATION;
        if (finished && first == second && knockout) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An elimination match requires a winner");
        }
        Integer winner = finished && first != second ? (first > second ? match.first() : match.second()) : null;
        matches.score(match.id(), first, second, winner, finished, false);
        if (finished) {
            List<TournamentMatch> history = matches.findAll(tournament.getId());
            if (history.stream().allMatch(item -> item.status() == TournamentMatch.Status.FINISHED)) {
                schedule(tournament, TournamentBracket.nextRound(tournament.getFormat(),
                        List.copyOf(matches.participants(tournament.getId()).keySet()), history));
            }
        }
        changed(tournament);
    }

    private List<StandingResponse> standings(Tournament tournament) {
        return TournamentBracket.standings(matches.participants(tournament.getId()),
                matches.findAll(tournament.getId()), tournament.getFormat());
    }

    private void generate(Tournament tournament, List<Integer> participants) {
        switch (tournament.getFormat()) {
            case SINGLE_ELIMINATION -> singleElimination(tournament, participants);
            case ROUND_ROBIN -> schedule(tournament, TournamentBracket.roundRobin(participants));
            case DOUBLE_ELIMINATION, SWISS -> schedule(tournament,
                    TournamentBracket.nextRound(tournament.getFormat(), participants, List.of()));
        }
        changed(tournament);
    }

    private void singleElimination(Tournament tournament, List<Integer> participants) {
        int rounds = Integer.SIZE - Integer.numberOfLeadingZeros(participants.size() - 1);
        int[] next = {};
        for (int round = rounds; round >= 1; round--) {
            int[] current = new int[1 << (rounds - round)];
            for (int index = 0; index < current.length; index++) {
                Integer first = round == 1 ? participants.get(index) : null;
                int secondSeed = index + current.length;
                Integer second = round == 1 && secondSeed < participants.size() ? participants.get(secondSeed) : null;
                current[index] = matches.schedule(tournament.getId(), round, "SINGLE", tournament.getStartDate(),
                        first, second, next.length == 0 ? null : next[index / 2], next.length == 0 ? null : index % 2 + 1);
                if (first != null && second == null) matches.score(current[index], null, null, first, true, true);
            }
            next = current;
        }
    }

    private void schedule(Tournament tournament, List<TournamentBracket.Pair> pairs) {
        for (var pair : pairs) {
            int id = matches.schedule(tournament.getId(), pair.round(), pair.stage(), tournament.getStartDate(),
                    pair.first(), pair.second(), null, null);
            if (pair.second() == null) matches.score(id, null, null, pair.first(), true, true);
        }
    }

    private Tournament activeTournament(int actor, int id) {
        Tournament tournament = tournament(id, true);
        validator.validateOwner(actor, tournament);
        if (tournament.getStatus() != Tournament.Status.ONGOING) throw conflict("Tournament is not active");
        return tournament;
    }

    private Tournament tournament(int id, boolean lock) {
        return (lock ? tournaments.findForUpdate(id) : tournaments.findById(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tournament not found"));
    }

    private TournamentMatch playable(int tournamentId, int matchId) {
        TournamentMatch match = matches.find(tournamentId, matchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Match not found"));
        if (!match.hasBothParticipants() || (match.status() != TournamentMatch.Status.SCHEDULED
                && match.status() != TournamentMatch.Status.LIVE)) {
            throw conflict("Match requires two participants and must be open");
        }
        return match;
    }

    private void changed(Tournament tournament) {
        events.publishEvent(new MatchChanged(tournament.getId()));
    }

    private static String name(Map<Integer, String> names, Integer participant) {
        return participant == null ? null : names.get(participant);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
