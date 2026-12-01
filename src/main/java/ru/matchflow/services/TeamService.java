package ru.matchflow.services;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.matchflow.dto.TeamRequest;
import ru.matchflow.dto.TeamResponse;
import ru.matchflow.entities.Team;
import ru.matchflow.entities.UserAccount;
import ru.matchflow.exceptions.custom.UserNotFoundException;
import ru.matchflow.repositories.TeamRepository;
import ru.matchflow.repositories.UserRepository;
import ru.matchflow.utils.TeamMapper;
import ru.matchflow.validators.TeamValidator;
import java.util.HashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TeamService {
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;
    private final TeamMapper teamMapper;
    private final TeamValidator teamValidator;

    @Transactional(readOnly = true)
    public List<TeamResponse> getCaptainTeams(int userId) {
        return teamRepository.findAllByCaptainIdOrderByNameAsc(userId).stream().map(teamMapper::fromEntity).toList();
    }

    @Transactional
    public TeamResponse createTeam(int userId, TeamRequest request) {
        teamValidator.validateCreation(userId, request);
        UserAccount captain = resolveUser(userId);
        HashSet<UserAccount> members = new HashSet<>();
        members.add(captain);
        for (Integer memberId : request.membersId()) members.add(resolveUser(memberId));
        Team team = Team.builder()
                .captain(captain)
                .name(request.name().trim())
                .tag(request.tag())
                .members(members)
                .build();
        return teamMapper.fromEntity(teamRepository.save(team));
    }

    private UserAccount resolveUser(Integer id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException("User not found"));
    }
}
