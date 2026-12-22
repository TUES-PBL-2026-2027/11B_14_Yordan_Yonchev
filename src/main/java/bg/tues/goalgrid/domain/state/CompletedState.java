package bg.tues.goalgrid.domain.state;

import bg.tues.goalgrid.domain.exception.InvalidStateException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;

import java.util.List;

public class CompletedState implements TournamentState {
    @Override
    public TournamentStatus getStatus() {
        return TournamentStatus.COMPLETED;
    }

    @Override
    public void addParticipant(Tournament tournament, Team team) {
        throw new InvalidStateException("Турнирът е приключил и участниците не могат да се променят.");
    }

    @Override
    public void removeParticipant(Tournament tournament, int teamId) {
        throw new InvalidStateException("Турнирът е приключил и участниците не могат да се променят.");
    }

    @Override
    public List<Match> confirm(Tournament tournament, TournamentFormatStrategy strategy, List<Team> teams) {
        throw new InvalidStateException("Турнирът вече е приключил.");
    }

    @Override
    public void ensureCanRecordMatch() {
        throw new InvalidStateException("Турнирът е приключил — не могат да се записват нови резултати.");
    }

    @Override
    public void complete(Tournament tournament, int championTeamId) {
        throw new InvalidStateException("Турнирът вече е приключил.");
    }
}
