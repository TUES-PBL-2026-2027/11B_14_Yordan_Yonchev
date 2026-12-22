package bg.tues.goalgrid.domain.repository;

import bg.tues.goalgrid.domain.model.Team;

import java.util.List;
import java.util.Optional;

public interface TeamRepository {
    Team save(Team team);

    Team update(Team team);

    Optional<Team> findById(int teamId);

    Optional<Team> findByName(String name);

    List<Team> findAll();

    List<Team> findByIds(List<Integer> teamIds);

    boolean deleteById(int teamId);

    boolean isTeamUsedInAnyTournament(int teamId);
}
