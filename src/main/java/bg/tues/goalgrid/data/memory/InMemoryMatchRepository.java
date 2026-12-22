package bg.tues.goalgrid.data.memory;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.repository.MatchRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

public class InMemoryMatchRepository implements MatchRepository {
    private final Map<Integer, Match> storage = new LinkedHashMap<>();
    private final AtomicInteger idSequence = new AtomicInteger(1);

    @Override
    public List<Match> saveAll(List<Match> matches) {
        if (matches == null || matches.isEmpty()) {
            return List.of();
        }
        List<Match> orderedForInsert = new ArrayList<>(matches);
        orderedForInsert.sort(Comparator
                .comparingInt(Match::getRoundNumber).reversed()
                .thenComparingInt(Match::getBracketPosition));

        for (Match match : orderedForInsert) {
            match.resolveNextMatchIdFromRef();
            int id = idSequence.getAndIncrement();
            match.setMatchId(id);
            storage.put(id, copyMatch(match));
        }

        List<Match> result = new ArrayList<>(matches);
        result.sort(Comparator
                .comparingInt(Match::getRoundNumber)
                .thenComparingInt(Match::getBracketPosition));
        return result.stream().map(this::copyMatch).toList();
    }

    @Override
    public Match update(Match match) {
        if (!storage.containsKey(match.getMatchId())) {
            throw new EntityNotFoundException("Мач с ID " + match.getMatchId() + " не е намерен.");
        }
        Match copy = copyMatch(match);
        storage.put(copy.getMatchId(), copy);
        return copyMatch(copy);
    }

    @Override
    public Optional<Match> findById(int matchId) {
        Match match = storage.get(matchId);
        return match != null ? Optional.of(copyMatch(match)) : Optional.empty();
    }

    @Override
    public List<Match> findByTournament(int tournamentId) {
        return storage.values().stream()
                .filter(m -> m.getTournamentId() == tournamentId)
                .sorted(Comparator
                        .comparingInt(Match::getRoundNumber)
                        .thenComparingInt(Match::getBracketPosition))
                .map(this::copyMatch)
                .toList();
    }

    public void deleteByTournament(int tournamentId) {
        storage.entrySet().removeIf(e -> e.getValue().getTournamentId() == tournamentId);
    }

    private Match copyMatch(Match m) {
        return new Match(
                m.getMatchId(),
                m.getTournamentId(),
                m.getStage(),
                m.getRoundNumber(),
                m.getBracketPosition(),
                m.getHomeTeamId(),
                m.getAwayTeamId(),
                m.getMatchDate(),
                m.getStatus(),
                m.getHomeScore(),
                m.getAwayScore(),
                m.getPenaltyHomeScore(),
                m.getPenaltyAwayScore(),
                m.getWinnerTeamId(),
                m.getNextMatchId(),
                m.getNextMatchSlot()
        );
    }
}
