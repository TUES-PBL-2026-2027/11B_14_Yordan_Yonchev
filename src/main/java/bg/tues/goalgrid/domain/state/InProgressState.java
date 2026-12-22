package bg.tues.goalgrid.domain.state;

import bg.tues.goalgrid.domain.exception.InvalidStateException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;

import java.util.List;

public class InProgressState implements TournamentState {
    @Override
    public TournamentStatus getStatus() {
        return TournamentStatus.IN_PROGRESS;
    }

    @Override
    public void addParticipant(Tournament tournament, Team team) {
        throw new InvalidStateException("Не може да се добавят отбори след потвърждаване на турнира.");
    }

    @Override
    public void removeParticipant(Tournament tournament, int teamId) {
        throw new InvalidStateException("Не може да се премахват отбори след потвърждаване на турнира.");
    }

    @Override
    public List<Match> confirm(Tournament tournament, TournamentFormatStrategy strategy, List<Team> teams) {
        throw new InvalidStateException("Турнирът вече е потвърден и е в процес на провеждане.");
    }

    @Override
    public void ensureCanRecordMatch() {
        // Allowed while tournament is IN_PROGRESS
    }

    @Override
    public void complete(Tournament tournament, int championTeamId) {
        tournament.setWinnerTeamIdInternal(championTeamId);
        tournament.transitionTo(new CompletedState());
    }
}
