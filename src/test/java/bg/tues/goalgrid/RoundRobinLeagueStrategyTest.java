package bg.tues.goalgrid;

import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchStage;
import bg.tues.goalgrid.domain.model.MatchStatus;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.strategy.RoundRobinLeagueStrategy;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundRobinLeagueStrategyTest {
    private final RoundRobinLeagueStrategy strategy = new RoundRobinLeagueStrategy(new Random(7L));

    private Tournament createLeague() {
        return new Tournament(1, "League", TournamentFormat.LEAGUE, TournamentStatus.DRAFT,
                LocalDate.of(2026, 12, 20), null, OffsetDateTime.now());
    }

    private List<Team> createTeams(int count) {
        List<Team> teams = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            teams.add(new Team(i, "Club " + i, 1960 + i, null, "Coach " + i, OffsetDateTime.now()));
        }
        return teams;
    }

    @Test
    void validateTeams_fewerThanThree_throwsValidationException() {
        assertThrows(ValidationException.class, () -> strategy.validateTeams(2));
        TeamSelectionEvaluation eval = strategy.evaluateTeamSelection(2);
        assertFalse(eval.canConfirm());
        assertTrue(eval.warnings().isEmpty());
    }

    @Test
    void generateLeagueSchedule_withOddNumberOfTeams_pairsEveryTeamOnce() {
        List<Team> teams = createTeams(5);
        List<Match> matches = strategy.generateMatches(createLeague(), teams);

        // 5 * 4 / 2 = 10 matches
        assertEquals(10, matches.size());
        verifyEveryPairAppearsOnce(matches, 5);

        TeamSelectionEvaluation eval = strategy.evaluateTeamSelection(5);
        assertTrue(eval.canConfirm());
        assertTrue(eval.oddTeamCount());
        assertEquals(0, eval.byeCount());
        assertTrue(eval.warnings().isEmpty());
    }

    @Test
    void generateLeagueSchedule_withEvenNumberOfTeams_pairsEveryTeamOnce() {
        List<Team> teams = createTeams(6);
        List<Match> matches = strategy.generateMatches(createLeague(), teams);

        // 6 * 5 / 2 = 15 matches
        assertEquals(15, matches.size());
        verifyEveryPairAppearsOnce(matches, 6);
    }

    private void verifyEveryPairAppearsOnce(List<Match> matches, int teamCount) {
        Set<String> seenPairs = new HashSet<>();
        for (Match match : matches) {
            assertEquals(MatchStage.LEAGUE_ROUND, match.getStage());
            assertEquals(MatchStatus.SCHEDULED, match.getStatus());
            int a = Math.min(match.getHomeTeamId(), match.getAwayTeamId());
            int b = Math.max(match.getHomeTeamId(), match.getAwayTeamId());
            assertTrue(seenPairs.add(a + "-" + b), "Duplicate fixture: " + a + " vs " + b);
        }
        assertEquals(teamCount * (teamCount - 1) / 2, seenPairs.size());
    }
}
