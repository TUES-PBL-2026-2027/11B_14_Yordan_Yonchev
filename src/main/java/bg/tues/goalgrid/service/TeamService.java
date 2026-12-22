package bg.tues.goalgrid.service;

import bg.tues.goalgrid.domain.exception.DuplicateEntityException;
import bg.tues.goalgrid.domain.exception.EntityInUseException;
import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.repository.TeamRepository;

import java.util.List;
import java.util.Optional;

public class TeamService {
    private final TeamRepository teamRepository;

    public TeamService(TeamRepository teamRepository) {
        this.teamRepository = teamRepository;
    }

    public Team createTeam(String name, int foundedYear, String emblemUrl, String coachName) {
        Team team = Team.create(name, foundedYear, emblemUrl, coachName);
        if (teamRepository.findByName(team.getName()).isPresent()) {
            throw new DuplicateEntityException("Отбор с име '" + team.getName() + "' вече съществува.");
        }
        return teamRepository.save(team);
    }

    public Team getTeam(int teamId) {
        return teamRepository.findById(teamId)
                .orElseThrow(() -> new EntityNotFoundException("Отбор с ID " + teamId + " не е намерен."));
    }

    public List<Team> listTeams() {
        return teamRepository.findAll();
    }

    public Team updateTeam(int teamId, String name, int foundedYear, String emblemUrl, String coachName) {
        Team existing = getTeam(teamId);
        existing.updateDetails(name, foundedYear, emblemUrl, coachName);

        Optional<Team> byName = teamRepository.findByName(existing.getName());
        if (byName.isPresent() && !byName.get().getTeamId().equals(teamId)) {
            throw new DuplicateEntityException("Друг отбор с име '" + existing.getName() + "' вече съществува.");
        }
        return teamRepository.update(existing);
    }

    public Team updateEmblemUrl(int teamId, String emblemUrl) {
        Team existing = getTeam(teamId);
        existing.updateEmblemUrl(emblemUrl);
        return teamRepository.update(existing);
    }

    public void deleteTeam(int teamId) {
        Team existing = getTeam(teamId);
        if (teamRepository.isTeamUsedInAnyTournament(teamId)) {
            throw new EntityInUseException(
                    "Отборът '" + existing.getName() + "' участва в турнир и не може да бъде изтрит."
            );
        }
        teamRepository.deleteById(teamId);
    }
}
