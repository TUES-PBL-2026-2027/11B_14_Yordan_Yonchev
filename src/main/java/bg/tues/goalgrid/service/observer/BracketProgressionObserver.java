package bg.tues.goalgrid.service.observer;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.repository.MatchRepository;
import bg.tues.goalgrid.domain.repository.TournamentRepository;

public class BracketProgressionObserver implements MatchResultObserver {
    private final MatchRepository matchRepository;
    private final TournamentRepository tournamentRepository;

    public BracketProgressionObserver(MatchRepository matchRepository, TournamentRepository tournamentRepository) {
        this.matchRepository = matchRepository;
        this.tournamentRepository = tournamentRepository;
    }

    @Override
    public void onMatchCompleted(Match completedMatch) {
        if (!completedMatch.isKnockoutMatch()) {
            return;
        }

        Integer loserTeamId = completedMatch.getLoserTeamId();
        if (loserTeamId != null) {
            tournamentRepository.updateParticipantStatus(
                    completedMatch.getTournamentId(),
                    loserTeamId,
                    ParticipationStatus.ELIMINATED
            );
        }

        Integer nextMatchId = completedMatch.getNextMatchId();
        Integer winnerTeamId = completedMatch.getWinnerTeamId();
        if (nextMatchId != null && winnerTeamId != null) {
            Match nextMatch = matchRepository.findById(nextMatchId)
                    .orElseThrow(() -> new EntityNotFoundException("Следващият мач не е намерен: " + nextMatchId));
            nextMatch.assignTeamToSlot(winnerTeamId, completedMatch.getNextMatchSlot());
            matchRepository.update(nextMatch);
        }
    }
}
