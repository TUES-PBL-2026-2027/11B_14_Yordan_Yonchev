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
import bg.tues.goalgrid.domain.strategy.KnockoutStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnockoutStrategyTest {
    private final KnockoutStrategy strategy = new KnockoutStrategy(new Random(42L));

    private Tournament createTournament() {
        return new Tournament(1, "Cup", TournamentFormat.KNOCKOUT, TournamentStatus.DRAFT,
                LocalDate.of(2026, 12, 20), null, OffsetDateTime.now());
    }

    private List<Team> createTeams(int count) {
        List<Team> teams = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            teams.add(new Team(i, "Team " + i, 1950 + i, null, "Coach " + i, OffsetDateTime.now()));
        }
        return teams;
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 17, 32})
    void validateTeams_outsideSupportedRange_throwsValidationException(int count) {
        assertThrows(ValidationException.class, () -> strategy.validateTeams(count));
        TeamSelectionEvaluation eval = strategy.evaluateTeamSelection(count);
        assertFalse(eval.canConfirm());
        assertEquals(0, eval.byeCount());
        assertNull(eval.targetBracketSize());
        assertTrue(eval.warnings().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 4, 8, 16})
    void evaluateTeamSelection_powerOfTwo_hasNoWarnings(int count) {
        TeamSelectionEvaluation eval = strategy.evaluateTeamSelection(count);

        assertTrue(eval.canConfirm());
        assertFalse(eval.oddTeamCount());
        assertEquals(0, eval.byeCount());
        assertEquals(count, eval.targetBracketSize());
        assertTrue(eval.warnings().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 5, 7, 9, 11, 13, 15})
    void evaluateTeamSelection_oddTeamCount_returnsOddByeWarning(int count) {
        TeamSelectionEvaluation eval = strategy.evaluateTeamSelection(count);

        assertTrue(eval.canConfirm());
        assertTrue(eval.oddTeamCount());
        assertEquals(KnockoutStrategy.nextPowerOfTwo(count), eval.targetBracketSize());
        assertEquals(KnockoutStrategy.nextPowerOfTwo(count) - count, eval.byeCount());
        assertEquals(1, eval.warnings().size());
        assertEquals(KnockoutStrategy.WARNING_CODE_ODD_BYE, eval.warnings().getFirst().code());
        assertEquals(KnockoutStrategy.SEVERITY_WARNING, eval.warnings().getFirst().severity());
        assertTrue(eval.warnings().getFirst().message().contains("нечетен"));
    }

    @Test
    void evaluateTeamSelection_threeTeams_includesConcreteExampleInWarningMessage() {
        TeamSelectionEvaluation eval = strategy.evaluateTeamSelection(3);

        assertEquals(1, eval.byeCount());
        assertEquals(4, eval.targetBracketSize());
        String msg = eval.warnings().getFirst().message();
        assertTrue(msg.contains("Отбор 1"));
        assertTrue(msg.contains("Отбор 2"));
        assertTrue(msg.contains("Отбор 3"));
    }

    @ParameterizedTest
    @ValueSource(ints = {6, 10, 12, 14})
    void evaluateTeamSelection_evenNonPowerOfTwo_returnsNonPowerOfTwoByeWarning(int count) {
        TeamSelectionEvaluation eval = strategy.evaluateTeamSelection(count);

        assertTrue(eval.canConfirm());
        assertFalse(eval.oddTeamCount());
        assertEquals(KnockoutStrategy.nextPowerOfTwo(count) - count, eval.byeCount());
        assertEquals(1, eval.warnings().size());
        assertEquals(KnockoutStrategy.WARNING_CODE_NON_POWER_OF_TWO_BYE, eval.warnings().getFirst().code());
    }

    @Test
    void generateMatches_withThreeTeams_placesOneByeDirectlyInFinal() {
        List<Match> matches = strategy.generateMatches(createTournament(), createTeams(3));

        assertEquals(2, matches.size());
        Match semi = matches.get(0);
        Match fin = matches.get(1);

        assertEquals(MatchStage.SEMI_FINAL, semi.getStage());
        assertEquals(MatchStatus.SCHEDULED, semi.getStatus());
        assertNotNull(semi.getHomeTeamId());
        assertNotNull(semi.getAwayTeamId());
        assertEquals(fin, semi.getNextMatchRef());

        assertEquals(MatchStage.FINAL, fin.getStage());
        assertEquals(MatchStatus.PENDING_TEAMS, fin.getStatus());
        assertTrue(fin.hasByeSlotWaiting());
        assertNull(fin.getHomeTeamId());
        assertNotNull(fin.getAwayTeamId());
    }

    @Test
    void generateMatches_withFiveTeams_createsOneQfOnePendingSfOneScheduledSfAndFinal() {
        List<Match> matches = strategy.generateMatches(createTournament(), createTeams(5));

        assertEquals(4, matches.size());
        long qfCount = matches.stream().filter(m -> m.getStage() == MatchStage.QUARTER_FINAL).count();
        long sfCount = matches.stream().filter(m -> m.getStage() == MatchStage.SEMI_FINAL).count();
        long finCount = matches.stream().filter(m -> m.getStage() == MatchStage.FINAL).count();
        assertEquals(1, qfCount);
        assertEquals(2, sfCount);
        assertEquals(1, finCount);

        Match sf1 = matches.get(1);
        Match sf2 = matches.get(2);
        assertEquals(MatchStatus.PENDING_TEAMS, sf1.getStatus());
        assertTrue(sf1.hasByeSlotWaiting());
        assertEquals(MatchStatus.SCHEDULED, sf2.getStatus());
        assertNotNull(sf2.getHomeTeamId());
        assertNotNull(sf2.getAwayTeamId());
    }

    @Test
    void generateMatches_forEveryCountFrom2To16_assignsEveryTeamExactlyOnceAndCreatesNMinusOneMatches() {
        for (int n = 2; n <= 16; n++) {
            List<Team> teams = createTeams(n);
            List<Match> matches = strategy.generateMatches(createTournament(), teams);

            assertEquals(n - 1, matches.size(), "Expected n-1 matches for n=" + n);

            Set<Integer> assignedTeamIds = new HashSet<>();
            int assignmentCount = 0;
            for (Match match : matches) {
                if (match.getHomeTeamId() != null) {
                    assertTrue(assignedTeamIds.add(match.getHomeTeamId()), "Duplicate team placement for n=" + n);
                    assignmentCount++;
                }
                if (match.getAwayTeamId() != null) {
                    assertTrue(assignedTeamIds.add(match.getAwayTeamId()), "Duplicate team placement for n=" + n);
                    assignmentCount++;
                }
                if (match.getStatus() == MatchStatus.SCHEDULED) {
                    assertNotNull(match.getHomeTeamId());
                    assertNotNull(match.getAwayTeamId());
                }
            }
            assertEquals(n, assignmentCount, "Every team must be placed exactly once for n=" + n);
            assertEquals(n, assignedTeamIds.size());
        }
    }
}
