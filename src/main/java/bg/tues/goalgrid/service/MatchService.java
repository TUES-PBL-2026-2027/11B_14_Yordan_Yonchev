package bg.tues.goalgrid.service;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.repository.MatchRepository;
import bg.tues.goalgrid.domain.repository.TournamentRepository;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;
import bg.tues.goalgrid.service.observer.MatchResultObserver;

import java.util.List;
import java.util.Map;

public class MatchService {
    private final MatchRepository matchRepository;
    private final TournamentRepository tournamentRepository;
    private final Map<TournamentFormat, TournamentFormatStrategy> strategies;
    private final List<MatchResultObserver> observers;

    public MatchService(
            MatchRepository matchRepository,
            TournamentRepository tournamentRepository,
            Map<TournamentFormat, TournamentFormatStrategy> strategies,
            List<MatchResultObserver> observers
    ) {
        this.matchRepository = matchRepository;
        this.tournamentRepository = tournamentRepository;
        this.strategies = strategies;
        this.observers = List.copyOf(observers);
    }

    public Match getMatch(int matchId) {
        return matchRepository.findById(matchId)
                .orElseThrow(() -> new EntityNotFoundException("Мач с ID " + matchId + " не е намерен."));
    }

    public Match recordResult(
            int matchId,
            int homeScore,
            int awayScore,
            Integer penaltyHomeScore,
            Integer penaltyAwayScore
    ) {
        Match match = getMatch(matchId);
        Tournament tournament = tournamentRepository.findById(match.getTournamentId())
                .orElseThrow(() -> new EntityNotFoundException("Турнирът не е намерен: " + match.getTournamentId()));

        tournament.ensureCanRecordMatch();

        TournamentFormatStrategy strategy = strategies.get(tournament.getFormat());
        if (strategy == null) {
            throw new ValidationException("Няма регистрирана стратегия за формат: " + tournament.getFormat());
        }

        match.recordResult(homeScore, awayScore, penaltyHomeScore, penaltyAwayScore, strategy.isDrawAllowed());
        Match updated = matchRepository.update(match);

        for (MatchResultObserver observer : observers) {
            observer.onMatchCompleted(updated);
        }

        return updated;
    }
}
