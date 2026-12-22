package bg.tues.goalgrid.service;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.LeagueStanding;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentParticipant;
import bg.tues.goalgrid.domain.repository.MatchRepository;
import bg.tues.goalgrid.domain.repository.TeamRepository;
import bg.tues.goalgrid.domain.repository.TournamentRepository;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class TournamentService {
    private final TournamentRepository tournamentRepository;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final Map<TournamentFormat, TournamentFormatStrategy> strategies;

    public TournamentService(
            TournamentRepository tournamentRepository,
            TeamRepository teamRepository,
            MatchRepository matchRepository,
            Map<TournamentFormat, TournamentFormatStrategy> strategies
    ) {
        this.tournamentRepository = tournamentRepository;
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.strategies = strategies;
    }

    public Tournament createTournament(String name, TournamentFormat format, LocalDate startDate) {
        Tournament tournament = Tournament.createDraft(name, format, startDate);
        return tournamentRepository.save(tournament);
    }

    public List<Tournament> listTournaments() {
        List<Tournament> tournaments = tournamentRepository.findAll();
        for (Tournament tournament : tournaments) {
            tournament.loadParticipants(tournamentRepository.findParticipants(tournament.getTournamentId()));
        }
        return tournaments;
    }

    public Tournament getTournament(int tournamentId) {
        Tournament tournament = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new EntityNotFoundException("Турнир с ID " + tournamentId + " не е намерен."));
        tournament.loadParticipants(tournamentRepository.findParticipants(tournamentId));
        tournament.loadMatches(matchRepository.findByTournament(tournamentId));
        return tournament;
    }

    public void deleteTournament(int tournamentId) {
        if (!tournamentRepository.deleteById(tournamentId)) {
            throw new EntityNotFoundException("Турнир с ID " + tournamentId + " не е намерен.");
        }
    }

    public Tournament addParticipants(int tournamentId, List<Integer> teamIds) {
        if (teamIds == null || teamIds.isEmpty()) {
            throw new ValidationException("Списъкът с отбори не може да бъде празен.");
        }
        Tournament tournament = getTournament(tournamentId);
        List<Integer> uniqueTeamIds = deduplicateTeamIds(teamIds);
        List<Team> teams = fetchAndVerifyTeams(uniqueTeamIds);

        for (Team team : teams) {
            tournament.addParticipant(team);
        }
        for (Team team : teams) {
            tournamentRepository.saveParticipant(tournamentId, team.getTeamId(), ParticipationStatus.REGISTERED);
        }
        return getTournament(tournamentId);
    }

    public Tournament replaceParticipants(int tournamentId, List<Integer> teamIds) {
        Tournament tournament = getTournament(tournamentId);
        tournament.ensureCanModifyParticipants();

        List<Integer> safeTeamIds = teamIds == null ? List.of() : deduplicateTeamIds(teamIds);
        if (!safeTeamIds.isEmpty()) {
            fetchAndVerifyTeams(safeTeamIds);
        }

        tournamentRepository.replaceParticipants(tournamentId, safeTeamIds);
        return getTournament(tournamentId);
    }

    public Tournament removeParticipant(int tournamentId, int teamId) {
        Tournament tournament = getTournament(tournamentId);
        tournament.removeParticipant(teamId);
        tournamentRepository.deleteParticipant(tournamentId, teamId);
        return getTournament(tournamentId);
    }

    public TeamSelectionEvaluation evaluateSelection(Tournament tournament) {
        TournamentFormatStrategy strategy = getStrategy(tournament.getFormat());
        return strategy.evaluateTeamSelection(tournament.getParticipants().size());
    }

    public TeamSelectionEvaluation evaluateSelection(int tournamentId, Integer overrideTeamCount) {
        Tournament tournament = getTournament(tournamentId);
        TournamentFormatStrategy strategy = getStrategy(tournament.getFormat());
        int count = overrideTeamCount != null ? overrideTeamCount : tournament.getParticipants().size();
        return strategy.evaluateTeamSelection(count);
    }

    public TeamSelectionEvaluation evaluateSelectionForFormat(TournamentFormat format, int teamCount) {
        if (format == null) {
            throw new ValidationException("Форматът на турнира е задължителен.");
        }
        return getStrategy(format).evaluateTeamSelection(teamCount);
    }

    public Tournament confirmTournament(int tournamentId) {
        Tournament tournament = getTournament(tournamentId);
        TournamentFormatStrategy strategy = getStrategy(tournament.getFormat());

        List<Integer> participantTeamIds = tournament.getParticipants().stream()
                .map(TournamentParticipant::getTeamId)
                .toList();
        List<Team> teams = fetchAndVerifyTeams(participantTeamIds);

        List<Match> generatedMatches = tournament.confirm(strategy, teams);
        tournamentRepository.update(tournament);
        tournamentRepository.updateAllParticipantsStatus(tournamentId, ParticipationStatus.ACTIVE);
        matchRepository.saveAll(generatedMatches);

        return getTournament(tournamentId);
    }

    public TournamentBracketView getBracket(int tournamentId) {
        Tournament tournament = getTournament(tournamentId);
        List<TournamentParticipant> participants = tournament.getParticipants();
        List<Integer> teamIds = participants.stream().map(TournamentParticipant::getTeamId).toList();
        Map<Integer, Team> teamsById = new LinkedHashMap<>();
        if (!teamIds.isEmpty()) {
            for (Team team : teamRepository.findByIds(teamIds)) {
                teamsById.put(team.getTeamId(), team);
            }
        }

        List<Match> matches = tournament.getMatches();
        List<LeagueStanding> standings = tournament.getFormat() == TournamentFormat.LEAGUE
                ? tournamentRepository.findLeagueStandings(tournamentId)
                : List.of();
        TeamSelectionEvaluation selectionEvaluation = evaluateSelection(tournament);

        return new TournamentBracketView(tournament, teamsById, matches, standings, selectionEvaluation);
    }

    public Map<Integer, Team> loadTeamsMapForTournament(Tournament tournament) {
        List<Integer> teamIds = tournament.getParticipants().stream()
                .map(TournamentParticipant::getTeamId)
                .toList();
        if (teamIds.isEmpty()) {
            return Map.of();
        }
        return teamRepository.findByIds(teamIds).stream()
                .collect(Collectors.toMap(Team::getTeamId, t -> t, (a, b) -> a, LinkedHashMap::new));
    }

    private TournamentFormatStrategy getStrategy(TournamentFormat format) {
        TournamentFormatStrategy strategy = strategies.get(format);
        if (strategy == null) {
            throw new ValidationException("Няма регистрирана стратегия за формат: " + format);
        }
        return strategy;
    }

    private List<Integer> deduplicateTeamIds(List<Integer> teamIds) {
        Set<Integer> unique = new LinkedHashSet<>();
        for (Integer id : teamIds) {
            if (id == null || id < 1) {
                throw new ValidationException("Невалиден идентификатор на отбор: " + id);
            }
            if (!unique.add(id)) {
                throw new ValidationException("Дублиран отбор в заявката (ID: " + id + ").");
            }
        }
        return new ArrayList<>(unique);
    }

    private List<Team> fetchAndVerifyTeams(List<Integer> teamIds) {
        if (teamIds.isEmpty()) {
            return List.of();
        }
        List<Team> found = teamRepository.findByIds(teamIds);
        if (found.size() != teamIds.size()) {
            Set<Integer> foundIds = found.stream().map(Team::getTeamId).collect(Collectors.toSet());
            List<Integer> missing = teamIds.stream().filter(id -> !foundIds.contains(id)).toList();
            throw new EntityNotFoundException("Следните отбори не съществуват: " + missing);
        }
        return found;
    }

    public record TournamentBracketView(
            Tournament tournament,
            Map<Integer, Team> teamsById,
            List<Match> matches,
            List<LeagueStanding> standings,
            TeamSelectionEvaluation selectionEvaluation
    ) {
    }
}
