package bg.tues.goalgrid.domain.state;

import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;

import java.util.List;

public interface TournamentState {
    TournamentStatus getStatus();

    void addParticipant(Tournament tournament, Team team);

    void removeParticipant(Tournament tournament, int teamId);

    List<Match> confirm(Tournament tournament, TournamentFormatStrategy strategy, List<Team> teams);

    void ensureCanRecordMatch();

    void complete(Tournament tournament, int championTeamId);
}
