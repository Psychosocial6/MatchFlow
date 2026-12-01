package ru.matchflow.services;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.matchflow.dto.AccountResponse;
import ru.matchflow.dto.ProfileApplicationResponse;
import ru.matchflow.dto.ProfileActivityResponse;
import ru.matchflow.dto.ProfileRequest;
import ru.matchflow.dto.ProfileTeamResponse;
import ru.matchflow.entities.UserAccount;
import ru.matchflow.repositories.UserRepository;

import java.net.URI;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProfileService {
    private final JdbcClient jdbc;
    private final UserRepository users;

    @Transactional
    public AccountResponse update(int userId, ProfileRequest request) {
        UserAccount user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        user.setUsername(request.username().strip());
        user.setAvatarUrl(avatar(request.avatarUrl()));
        return AccountResponse.fromEntity(users.saveAndFlush(user));
    }

    @Transactional(readOnly = true)
    public ProfileActivityResponse activity(int userId) {
        List<ProfileTeamResponse> teams = jdbc.sql("""
                SELECT t.id, t.name, t.tag, t.captain_id = :user
                FROM teams t JOIN team_members tm ON tm.team_id = t.id
                WHERE tm.user_id = :user ORDER BY t.id DESC
                """).param("user", userId).query((rs, row) -> new ProfileTeamResponse(
                rs.getInt(1), rs.getString(2), rs.getString(3), rs.getBoolean(4))).list();
        List<ProfileApplicationResponse> applications = jdbc.sql("""
                SELECT a.id, t.id, t.title, a.status, r.place
                FROM tournament_applications a JOIN tournaments t ON t.id = a.tournament_id
                LEFT JOIN tournament_results r ON r.participant_id = a.id AND t.status = 'FINISHED'
                WHERE a.user_id = :user OR EXISTS (
                    SELECT 1 FROM team_members tm WHERE tm.team_id = a.team_id AND tm.user_id = :user
                ) ORDER BY a.id DESC
                """).param("user", userId).query((rs, row) -> new ProfileApplicationResponse(
                rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4),
                rs.getObject(5, Integer.class))).list();
        long played = applications.stream().filter(application -> application.place() != null)
                .map(ProfileApplicationResponse::tournamentId).distinct().count();
        long won = applications.stream().filter(application -> Integer.valueOf(1).equals(application.place()))
                .map(ProfileApplicationResponse::tournamentId).distinct().count();
        long organized = jdbc.sql("SELECT count(*) FROM tournaments WHERE admin_id = :user")
                .param("user", userId).query(Long.class).single();
        return new ProfileActivityResponse(played, won, organized, teams, applications);
    }

    private static String avatar(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException ex) {
            throw invalidAvatar();
        }
        if (uri.getHost() == null || uri.getUserInfo() != null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw invalidAvatar();
        }
        return value;
    }

    private static ResponseStatusException invalidAvatar() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Avatar must be an HTTP(S) URL");
    }
}
