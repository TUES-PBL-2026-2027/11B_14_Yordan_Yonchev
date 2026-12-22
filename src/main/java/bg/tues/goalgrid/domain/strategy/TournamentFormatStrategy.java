package bg.tues.goalgrid.domain.strategy;

import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;

import java.util.List;

public interface TournamentFormatStrategy {
    TournamentFormat getFormat();

    void validateTeams(int teamCount);

    TeamSelectionEvaluation evaluateTeamSelection(int teamCount);

    List<Match> generateMatches(Tournament tournament, List<Team> teams);

    boolean isDrawAllowed();
}
