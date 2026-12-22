package bg.tues.goalgrid.domain.state;

import bg.tues.goalgrid.domain.exception.InvalidStateException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;

import java.util.List;

public class DraftState implements TournamentState {
    @Override
    public TournamentStatus getStatus() {
        return TournamentStatus.DRAFT;
    }

    @Override
    public void addParticipant(Tournament tournament, Team team) {
        tournament.addParticipantInternal(team);
    }

    @Override
    public void removeParticipant(Tournament tournament, int teamId) {
        tournament.removeParticipantInternal(teamId);
    }

    @Override
    public List<Match> confirm(Tournament tournament, TournamentFormatStrategy strategy, List<Team> teams) {
        strategy.validateTeams(teams.size());
        List<Match> generatedMatches = strategy.generateMatches(tournament, teams);
        tournament.activateParticipants();
        tournament.setMatchesInternal(generatedMatches);
        tournament.transitionTo(new InProgressState());
        return generatedMatches;
    }

    @Override
    public void ensureCanRecordMatch() {
        throw new InvalidStateException("Не може да се въвежда резултат преди турнирът да бъде потвърден.");
    }

    @Override
    public void complete(Tournament tournament, int championTeamId) {
        throw new InvalidStateException("Турнир в статус DRAFT не може да бъде завършен.");
    }
}
