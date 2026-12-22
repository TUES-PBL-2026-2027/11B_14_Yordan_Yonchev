package bg.tues.goalgrid;

import bg.tues.goalgrid.data.memory.InMemoryMatchRepository;
import bg.tues.goalgrid.data.memory.InMemoryTeamRepository;
import bg.tues.goalgrid.data.memory.InMemoryTournamentRepository;
import bg.tues.goalgrid.domain.exception.InvalidStateException;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.strategy.KnockoutStrategy;
import bg.tues.goalgrid.domain.strategy.RoundRobinLeagueStrategy;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;
import bg.tues.goalgrid.service.TeamService;
import bg.tues.goalgrid.service.TournamentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TournamentServiceTest {
    private TeamService teamService;
    private TournamentService tournamentService;

    @BeforeEach
    void setUp() {
        InMemoryTeamRepository teamRepository = new InMemoryTeamRepository();
        InMemoryMatchRepository matchRepository = new InMemoryMatchRepository();
        InMemoryTournamentRepository tournamentRepository = new InMemoryTournamentRepository(teamRepository, matchRepository);

        Map<TournamentFormat, TournamentFormatStrategy> strategies = new EnumMap<>(TournamentFormat.class);
        strategies.put(TournamentFormat.KNOCKOUT, new KnockoutStrategy(new Random(123L)));
        strategies.put(TournamentFormat.LEAGUE, new RoundRobinLeagueStrategy(new Random(123L)));

        this.teamService = new TeamService(teamRepository);
        this.tournamentService = new TournamentService(tournamentRepository, teamRepository, matchRepository, strategies);
    }

    @Test
    void draftSelectionWarnings_toggleAsTeamsAreAddedAndRemoved() {
        Team t1 = teamService.createTeam("T1", 1990, null, "C1");
        Team t2 = teamService.createTeam("T2", 1991, null, "C2");
        Team t3 = teamService.createTeam("T3", 1992, null, "C3");
        Team t4 = teamService.createTeam("T4", 1993, null, "C4");

        Tournament tournament = tournamentService.createTournament("Winter Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 22));
        int id = tournament.getTournamentId();

        // 2 teams -> even power of 2, no warning
        tournamentService.addParticipants(id, List.of(t1.getTeamId(), t2.getTeamId()));
        TeamSelectionEvaluation eval2 = tournamentService.evaluateSelection(id, null);
        assertFalse(eval2.oddTeamCount());
        assertEquals(0, eval2.byeCount());
        assertTrue(eval2.warnings().isEmpty());

        // 3 teams -> odd count, warning appears with byeCount=1
        tournamentService.addParticipants(id, List.of(t3.getTeamId()));
        TeamSelectionEvaluation eval3 = tournamentService.evaluateSelection(id, null);
        assertTrue(eval3.oddTeamCount());
        assertEquals(1, eval3.byeCount());
        assertEquals(1, eval3.warnings().size());
        assertEquals(KnockoutStrategy.WARNING_CODE_ODD_BYE, eval3.warnings().getFirst().code());

        // 4 teams -> even power of 2, warning disappears
        tournamentService.replaceParticipants(id, List.of(t1.getTeamId(), t2.getTeamId(), t3.getTeamId(), t4.getTeamId()));
        TeamSelectionEvaluation eval4 = tournamentService.evaluateSelection(id, null);
        assertFalse(eval4.oddTeamCount());
        assertEquals(0, eval4.byeCount());
        assertTrue(eval4.warnings().isEmpty());

        // Remove 1 team -> back to 3 teams, warning reappears
        tournamentService.removeParticipant(id, t4.getTeamId());
        TeamSelectionEvaluation evalBackTo3 = tournamentService.evaluateSelection(id, null);
        assertTrue(evalBackTo3.oddTeamCount());
        assertEquals(1, evalBackTo3.byeCount());
        assertEquals(1, evalBackTo3.warnings().size());
    }

    @Test
    void confirmTournament_whenAlreadyInProgress_throwsInvalidStateException() {
        Team t1 = teamService.createTeam("Alpha", 2000, null, "CA");
        Team t2 = teamService.createTeam("Beta", 2001, null, "CB");
        Tournament tournament = tournamentService.createTournament("Quick Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 25));
        tournamentService.addParticipants(tournament.getTournamentId(), List.of(t1.getTeamId(), t2.getTeamId()));

        Tournament confirmed = tournamentService.confirmTournament(tournament.getTournamentId());
        assertEquals(TournamentStatus.IN_PROGRESS, confirmed.getStatus());

        assertThrows(InvalidStateException.class, () -> tournamentService.confirmTournament(tournament.getTournamentId()));
    }

    @Test
    void addParticipant_afterTournamentConfirmed_throwsInvalidStateException() {
        Team t1 = teamService.createTeam("A", 2000, null, "CA");
        Team t2 = teamService.createTeam("B", 2001, null, "CB");
        Team t3 = teamService.createTeam("C", 2002, null, "CC");
        Tournament tournament = tournamentService.createTournament("Locked Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 25));
        tournamentService.addParticipants(tournament.getTournamentId(), List.of(t1.getTeamId(), t2.getTeamId()));
        tournamentService.confirmTournament(tournament.getTournamentId());

        assertThrows(InvalidStateException.class,
                () -> tournamentService.addParticipants(tournament.getTournamentId(), List.of(t3.getTeamId())));
        assertThrows(InvalidStateException.class,
                () -> tournamentService.replaceParticipants(tournament.getTournamentId(), List.of(t1.getTeamId(), t3.getTeamId())));
        assertThrows(InvalidStateException.class,
                () -> tournamentService.removeParticipant(tournament.getTournamentId(), t1.getTeamId()));
    }
}
