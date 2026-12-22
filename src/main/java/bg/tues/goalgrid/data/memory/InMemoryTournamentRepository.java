package bg.tues.goalgrid.data.memory;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.model.LeagueStanding;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchStatus;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentParticipant;
import bg.tues.goalgrid.domain.repository.TournamentRepository;
import bg.tues.goalgrid.domain.strategy.RoundRobinLeagueStrategy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

public class InMemoryTournamentRepository implements TournamentRepository {
    private final Map<Integer, Tournament> tournaments = new LinkedHashMap<>();
    private final Map<Integer, Map<Integer, ParticipationStatus>> participants = new LinkedHashMap<>();
    private final AtomicInteger idSequence = new AtomicInteger(1);
    private final InMemoryTeamRepository teamRepository;
    private final InMemoryMatchRepository matchRepository;

    public InMemoryTournamentRepository(
            InMemoryTeamRepository teamRepository,
            InMemoryMatchRepository matchRepository
    ) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.teamRepository.setUsageChecker(this::isTeamUsedInAnyTournament);
    }

    @Override
    public Tournament save(Tournament tournament) {
        int id = idSequence.getAndIncrement();
        Tournament copy = new Tournament(
                id,
                tournament.getName(),
                tournament.getFormat(),
                tournament.getStatus(),
                tournament.getStartDate(),
                tournament.getWinnerTeamId(),
                tournament.getCreatedAt()
        );
        tournaments.put(id, copy);
        participants.put(id, new LinkedHashMap<>());
        return copyTournament(copy);
    }

    @Override
    public Tournament update(Tournament tournament) {
        if (!tournaments.containsKey(tournament.getTournamentId())) {
            throw new EntityNotFoundException("Турнир с ID " + tournament.getTournamentId() + " не е намерен.");
        }
        Tournament copy = copyTournament(tournament);
        tournaments.put(copy.getTournamentId(), copy);
        return copyTournament(copy);
    }

    @Override
    public Optional<Tournament> findById(int tournamentId) {
        Tournament found = tournaments.get(tournamentId);
        return found != null ? Optional.of(copyTournament(found)) : Optional.empty();
    }

    @Override
    public List<Tournament> findAll() {
        return tournaments.values().stream()
                .sorted(Comparator.comparingInt(Tournament::getTournamentId).reversed())
                .map(this::copyTournament)
                .toList();
    }

    @Override
    public boolean deleteById(int tournamentId) {
        participants.remove(tournamentId);
        matchRepository.deleteByTournament(tournamentId);
        return tournaments.remove(tournamentId) != null;
    }

    @Override
    public void saveParticipant(int tournamentId, int teamId, ParticipationStatus status) {
        participants.computeIfAbsent(tournamentId, k -> new LinkedHashMap<>()).put(teamId, status);
    }

    @Override
    public void replaceParticipants(int tournamentId, List<Integer> teamIds) {
        Map<Integer, ParticipationStatus> map = new LinkedHashMap<>();
        for (Integer teamId : teamIds) {
            map.put(teamId, ParticipationStatus.REGISTERED);
        }
        participants.put(tournamentId, map);
    }

    @Override
    public void deleteParticipant(int tournamentId, int teamId) {
        Map<Integer, ParticipationStatus> map = participants.get(tournamentId);
        if (map != null) {
            map.remove(teamId);
        }
    }

    @Override
    public void updateParticipantStatus(int tournamentId, int teamId, ParticipationStatus status) {
        Map<Integer, ParticipationStatus> map = participants.get(tournamentId);
        if (map != null && map.containsKey(teamId)) {
            map.put(teamId, status);
        }
    }

    @Override
    public void updateAllParticipantsStatus(int tournamentId, ParticipationStatus status) {
        Map<Integer, ParticipationStatus> map = participants.get(tournamentId);
        if (map != null) {
            map.replaceAll((teamId, oldStatus) -> status);
        }
    }

    @Override
    public List<TournamentParticipant> findParticipants(int tournamentId) {
        Map<Integer, ParticipationStatus> map = participants.getOrDefault(tournamentId, Map.of());
        return map.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new TournamentParticipant(tournamentId, e.getKey(), e.getValue()))
                .toList();
    }

    @Override
    public List<LeagueStanding> findLeagueStandings(int tournamentId) {
        Tournament tournament = tournaments.get(tournamentId);
        if (tournament == null || tournament.getFormat() != TournamentFormat.LEAGUE) {
            return List.of();
        }

        Map<Integer, MutableStats> statsMap = new LinkedHashMap<>();
        for (TournamentParticipant participant : findParticipants(tournamentId)) {
            String teamName = teamRepository.findById(participant.getTeamId())
                    .map(Team::getName)
                    .orElse("Team #" + participant.getTeamId());
            statsMap.put(participant.getTeamId(), new MutableStats(participant.getTeamId(), teamName));
        }

        for (Match match : matchRepository.findByTournament(tournamentId)) {
            if (match.getStatus() != MatchStatus.FINISHED) {
                continue;
            }
            MutableStats home = statsMap.get(match.getHomeTeamId());
            MutableStats away = statsMap.get(match.getAwayTeamId());
            if (home != null && away != null) {
                home.record(match.getHomeScore(), match.getAwayScore());
                away.record(match.getAwayScore(), match.getHomeScore());
            }
        }

        List<MutableStats> sorted = new ArrayList<>(statsMap.values());
        sorted.sort(Comparator
                .comparingInt((MutableStats s) -> s.points).reversed()
                .thenComparingInt((MutableStats s) -> s.goalsFor - s.goalsAgainst).reversed()
                .thenComparingInt((MutableStats s) -> s.goalsFor).reversed()
                .thenComparing(s -> s.teamName));

        // Compute SQL RANK() semantics (ties share rank, next distinct skips)
        List<LeagueStanding> result = new ArrayList<>(sorted.size());
        int currentRank = 0;
        MutableStats previous = null;
        for (int i = 0; i < sorted.size(); i++) {
            MutableStats s = sorted.get(i);
            if (previous == null || !s.sameRankKey(previous)) {
                currentRank = i + 1;
            }
            previous = s;
            result.add(new LeagueStanding(
                    tournamentId,
                    s.teamId,
                    s.teamName,
                    s.played,
                    s.wins,
                    s.draws,
                    s.losses,
                    s.goalsFor,
                    s.goalsAgainst,
                    s.goalsFor - s.goalsAgainst,
                    s.points,
                    currentRank
            ));
        }
        return result;
    }

    private boolean isTeamUsedInAnyTournament(int teamId) {
        return participants.values().stream().anyMatch(m -> m.containsKey(teamId));
    }

    private Tournament copyTournament(Tournament t) {
        return new Tournament(
                t.getTournamentId(),
                t.getName(),
                t.getFormat(),
                t.getStatus(),
                t.getStartDate(),
                t.getWinnerTeamId(),
                t.getCreatedAt()
        );
    }

    private static final class MutableStats {
        final int teamId;
        final String teamName;
        int played;
        int wins;
        int draws;
        int losses;
        int goalsFor;
        int goalsAgainst;
        int points;

        MutableStats(int teamId, String teamName) {
            this.teamId = teamId;
            this.teamName = teamName;
        }

        void record(int gf, int ga) {
            played++;
            goalsFor += gf;
            goalsAgainst += ga;
            if (gf > ga) {
                wins++;
                points += RoundRobinLeagueStrategy.POINTS_FOR_WIN;
            } else if (gf == ga) {
                draws++;
                points += RoundRobinLeagueStrategy.POINTS_FOR_DRAW;
            } else {
                losses++;
                points += RoundRobinLeagueStrategy.POINTS_FOR_LOSS;
            }
        }

        boolean sameRankKey(MutableStats other) {
            return this.points == other.points
                    && (this.goalsFor - this.goalsAgainst) == (other.goalsFor - other.goalsAgainst)
                    && this.goalsFor == other.goalsFor
                    && this.teamName.equals(other.teamName);
        }
    }
}
