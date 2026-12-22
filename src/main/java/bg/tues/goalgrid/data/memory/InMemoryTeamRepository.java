package bg.tues.goalgrid.data.memory;

import bg.tues.goalgrid.domain.exception.DuplicateEntityException;
import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.repository.TeamRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;

public class InMemoryTeamRepository implements TeamRepository {
    private final Map<Integer, Team> storage = new LinkedHashMap<>();
    private final AtomicInteger idSequence = new AtomicInteger(1);
    private IntPredicate usageChecker = teamId -> false;

    public void setUsageChecker(IntPredicate usageChecker) {
        this.usageChecker = usageChecker != null ? usageChecker : teamId -> false;
    }

    @Override
    public Team save(Team team) {
        if (findByName(team.getName()).isPresent()) {
            throw new DuplicateEntityException("Отбор с име '" + team.getName() + "' вече съществува.");
        }
        int id = idSequence.getAndIncrement();
        Team copy = new Team(id, team.getName(), team.getFoundedYear(), team.getEmblemUrl(), team.getCoachName(), team.getCreatedAt());
        storage.put(id, copy);
        return copyTeam(copy);
    }

    @Override
    public Team update(Team team) {
        if (!storage.containsKey(team.getTeamId())) {
            throw new EntityNotFoundException("Отбор с ID " + team.getTeamId() + " не е намерен.");
        }
        Optional<Team> byName = findByName(team.getName());
        if (byName.isPresent() && !byName.get().getTeamId().equals(team.getTeamId())) {
            throw new DuplicateEntityException("Отбор с име '" + team.getName() + "' вече съществува.");
        }
        Team copy = copyTeam(team);
        storage.put(copy.getTeamId(), copy);
        return copyTeam(copy);
    }

    @Override
    public Optional<Team> findById(int teamId) {
        Team found = storage.get(teamId);
        return found != null ? Optional.of(copyTeam(found)) : Optional.empty();
    }

    @Override
    public Optional<Team> findByName(String name) {
        return storage.values().stream()
                .filter(t -> t.getName().equals(name))
                .findFirst()
                .map(this::copyTeam);
    }

    @Override
    public List<Team> findAll() {
        List<Team> result = new ArrayList<>();
        storage.values().stream()
                .sorted(Comparator.comparingInt(Team::getTeamId))
                .forEach(t -> result.add(copyTeam(t)));
        return result;
    }

    @Override
    public List<Team> findByIds(List<Integer> teamIds) {
        if (teamIds == null || teamIds.isEmpty()) {
            return List.of();
        }
        List<Team> result = new ArrayList<>();
        for (Integer id : teamIds) {
            Team team = storage.get(id);
            if (team != null) {
                result.add(copyTeam(team));
            }
        }
        result.sort(Comparator.comparingInt(Team::getTeamId));
        return result;
    }

    @Override
    public boolean deleteById(int teamId) {
        return storage.remove(teamId) != null;
    }

    @Override
    public boolean isTeamUsedInAnyTournament(int teamId) {
        return usageChecker.test(teamId);
    }

    private Team copyTeam(Team source) {
        return new Team(
                source.getTeamId(),
                source.getName(),
                source.getFoundedYear(),
                source.getEmblemUrl(),
                source.getCoachName(),
                source.getCreatedAt()
        );
    }
}
