package ru.matchflow.repositories;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import ru.matchflow.dto.StandingResponse;
import ru.matchflow.entities.TournamentMatch;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class TournamentMatchRepository {
    private static final String MATCH_COLUMNS = """
            id, participant1, participant2, winner_id, score1, score2, bracket_stage, round_number, status,
            start_date, winner_next_match_id, faceit_id, faceit_faction1_slot, bye
            """;
    private static final RowMapper<TournamentMatch> MATCH = (rs, row) -> new TournamentMatch(
            rs.getInt("id"), rs.getObject("participant1", Integer.class), rs.getObject("participant2", Integer.class),
            rs.getObject("winner_id", Integer.class), rs.getObject("score1", Integer.class),
            rs.getObject("score2", Integer.class), rs.getString("bracket_stage"), rs.getInt("round_number"),
            TournamentMatch.Status.valueOf(rs.getString("status")), rs.getObject("start_date", LocalDateTime.class),
            rs.getObject("winner_next_match_id", Integer.class), rs.getString("faceit_id"),
            rs.getObject("faceit_faction1_slot", Integer.class), rs.getBoolean("bye"));

    private final JdbcClient jdbc;

    public List<TournamentMatch> findAll(int tournamentId) {
        return jdbc.sql("SELECT " + MATCH_COLUMNS + " FROM matches WHERE tournament_id = :id ORDER BY round_number, id")
                .param("id", tournamentId).query(MATCH).list();
    }

    public Optional<TournamentMatch> find(int tournamentId, int matchId) {
        return jdbc.sql("SELECT " + MATCH_COLUMNS + " FROM matches WHERE tournament_id = :id AND id = :match")
                .param("id", tournamentId).param("match", matchId).query(MATCH).optional();
    }

    public Map<Integer, String> participants(int tournamentId) {
        return jdbc.sql("""
                SELECT a.id, coalesce(t.name, u.username) AS name FROM tournament_applications a
                LEFT JOIN teams t ON a.team_id = t.id LEFT JOIN users u ON a.user_id = u.id
                WHERE a.tournament_id = :id AND a.status = 'APPROVED' ORDER BY a.id
                """).param("id", tournamentId).query(rs -> {
            Map<Integer, String> names = new LinkedHashMap<>();
            while (rs.next()) names.put(rs.getInt("id"), rs.getString("name"));
            return names;
        });
    }

    public int schedule(int tournamentId, int round, String stage, LocalDateTime startDate,
                        Integer first, Integer second, Integer next, Integer nextSlot) {
        return jdbc.sql("""
                INSERT INTO matches(tournament_id, round_number, bracket_stage, start_date, status,
                    participant1, participant2, winner_next_match_id, winner_next_slot)
                VALUES(:id, :round, :stage, :start, 'SCHEDULED', :first, :second, :next, :slot) RETURNING id
                """).param("id", tournamentId).param("round", round).param("stage", stage).param("start", startDate)
                .param("first", first).param("second", second).param("next", next).param("slot", nextSlot)
                .query(Integer.class).single();
    }

    public void score(int matchId, Integer score1, Integer score2, Integer winner, boolean finished, boolean bye) {
        jdbc.sql("""
                UPDATE matches SET score1=:score1, score2=:score2, winner_id=:winner,
                    status=CAST(:status AS enum_status_match), bye=:bye WHERE id=:match
                """).param("match", matchId).param("score1", score1).param("score2", score2).param("winner", winner)
                .param("status", finished ? "FINISHED" : "LIVE").param("bye", bye).update();
    }

    public void clearUnplayed(int tournamentId) {
        jdbc.sql("DELETE FROM matches WHERE tournament_id=:id").param("id", tournamentId).update();
    }

    public Map<Integer, String> technicalReasons(int tournamentId) {
        return jdbc.sql("""
                SELECT DISTINCT ON (p.match_id) p.match_id, p.description
                FROM match_protocols p JOIN matches m ON m.id = p.match_id
                WHERE m.tournament_id = :id AND p.event_type = 'TECH_LOSS' ORDER BY p.match_id, p.id DESC
                """).param("id", tournamentId).query(rs -> {
            Map<Integer, String> reasons = new LinkedHashMap<>();
            while (rs.next()) reasons.put(rs.getInt("match_id"), rs.getString("description"));
            return reasons;
        });
    }

    public void recordTechnicalLoss(int tournamentId, int matchId, int organizerId, String reason) {
        jdbc.sql("INSERT INTO referees(tournament_id, user_id) VALUES (:id,:organizer) ON CONFLICT DO NOTHING")
                .param("id", tournamentId).param("organizer", organizerId).update();
        jdbc.sql("""
                INSERT INTO match_protocols(match_id,event_type,description,created_by,creation_date)
                SELECT :match,'TECH_LOSS',:reason,id,LOCALTIMESTAMP FROM referees
                WHERE tournament_id=:id AND user_id=:organizer
                """).param("match", matchId).param("reason", reason)
                .param("id", tournamentId).param("organizer", organizerId).update();
    }

    public void storeStandings(int tournamentId, List<StandingResponse> standings) {
        jdbc.sql("DELETE FROM tournament_results WHERE tournament_id = :id").param("id", tournamentId).update();
        for (StandingResponse standing : standings) {
            jdbc.sql("INSERT INTO tournament_results(tournament_id,participant_id,place) VALUES (:id,:participant,:place)")
                    .param("id", tournamentId).param("participant", standing.participantId())
                    .param("place", standing.place()).update();
        }
    }

    public void linkFaceit(int matchId, String faceitId, int slot) {
        jdbc.sql("UPDATE matches SET faceit_id=:faceit, faceit_faction1_slot=:slot WHERE id=:id")
                .param("id", matchId).param("faceit", faceitId).param("slot", slot).update();
    }

    public List<FaceitLink> activeFaceitLinks() {
        return jdbc.sql("""
                SELECT m.tournament_id,m.id,m.faceit_id,m.faceit_faction1_slot FROM matches m
                JOIN tournaments t ON t.id=m.tournament_id
                WHERE m.faceit_id IS NOT NULL AND m.status IN ('SCHEDULED','LIVE') AND t.status='ONGOING'
                ORDER BY m.id
                """).query((rs, row) -> new FaceitLink(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getInt(4))).list();
    }

    public record FaceitLink(int tournamentId, int matchId, String faceitId, int faction1Slot) {}
}
