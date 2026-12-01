package ru.matchflow.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.matchflow.entities.Team;
import java.util.List;

public interface TeamRepository extends JpaRepository<Team, Integer> {
    List<Team> findAllByCaptainIdOrderByNameAsc(Integer captainId);
}
