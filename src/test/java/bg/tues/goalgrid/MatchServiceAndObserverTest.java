package bg.tues.goalgrid;

import bg.tues.goalgrid.data.memory.InMemoryMatchRepository;
import bg.tues.goalgrid.data.memory.InMemoryTeamRepository;
import bg.tues.goalgrid.data.memory.InMemoryTournamentRepository;
import bg.tues.goalgrid.domain.model.LeagueStanding;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchStage;
import bg.tues.goalgrid.domain.model.MatchStatus;
import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentParticipant;
import bg.tues.goalgrid.domain.model.TournamentStatus;
import bg.tues.goalgrid.domain.strategy.KnockoutStrategy;
import bg.tues.goalgrid.domain.strategy.RoundRobinLeagueStrategy;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;
import bg.tues.goalgrid.service.MatchService;
import bg.tues.goalgrid.service.TeamService;
import bg.tues.goalgrid.service.TournamentService;
import bg.tues.goalgrid.service.observer.BracketProgressionObserver;
import bg.tues.goalgrid.service.observer.MatchResultObserver;
import bg.tues.goalgrid.service.observer.TournamentCompletionObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MatchServiceAndObserverTest {
    private TeamService teamService;
    private TournamentService tournamentService;
    private MatchService matchService;

    @BeforeEach
    void setUp() {
        InMemoryTeamRepository teamRepository = new InMemoryTeamRepository();
        InMemoryMatchRepository matchRepository = new InMemoryMatchRepository();
        InMemoryTournamentRepository tournamentRepository = new InMemoryTournamentRepository(teamRepository, matchRepository);

        Map<TournamentFormat, TournamentFormatStrategy> strategies = new EnumMap<>(TournamentFormat.class);
        strategies.put(TournamentFormat.KNOCKOUT, new KnockoutStrategy(new Random(99L)));
        strategies.put(TournamentFormat.LEAGUE, new RoundRobinLeagueStrategy(new Random(99L)));

        List<MatchResultObserver> observers = List.of(
                new BracketProgressionObserver(matchRepository, tournamentRepository),
                new TournamentCompletionObserver(matchRepository, tournamentRepository)
        );

        this.teamService = new TeamService(teamRepository);
        this.tournamentService = new TournamentService(tournamentRepository, teamRepository, matchRepository, strategies);
        this.matchService = new MatchService(matchRepository, tournamentRepository, strategies, observers);
    }

    private List<Integer> createTeamIds(int count) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            Team team = teamService.createTeam("Team " + i, 1980 + i, null, "Coach " + i);
            ids.add(team.getTeamId());
        }
        return ids;
    }

    @Test
    void recordKnockoutResult_drawWithoutPenalties_throwsIllegalArgumentException() {
        List<Integer> teamIds = createTeamIds(2);
        Tournament tournament = tournamentService.createTournament("Penalties Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 20));
        tournamentService.addParticipants(tournament.getTournamentId(), teamIds);
        Tournament confirmed = tournamentService.confirmTournament(tournament.getTournamentId());
        Match fin = confirmed.getMatches().getFirst();

        assertThrows(IllegalArgumentException.class,
                () -> matchService.recordResult(fin.getMatchId(), 1, 1, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> matchService.recordResult(fin.getMatchId(), 1, 1, 4, 4));
    }

    @Test
    void recordMatchResult_threeTeamKnockoutWithBye_completesEndToEnd() {
        List<Integer> teamIds = createTeamIds(3);
        Tournament tournament = tournamentService.createTournament("Tri Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 20));
        tournamentService.addParticipants(tournament.getTournamentId(), teamIds);
        Tournament confirmed = tournamentService.confirmTournament(tournament.getTournamentId());

        assertEquals(2, confirmed.getMatches().size());
        Match sf = confirmed.getMatches().get(0);
        Match finBefore = confirmed.getMatches().get(1);
        Integer byeTeamId = finBefore.getAwayTeamId();
        assertNotNull(byeTeamId);
        assertEquals(MatchStatus.PENDING_TEAMS, finBefore.getStatus());

        // Play SF
        Match finishedSf = matchService.recordResult(sf.getMatchId(), 2, 1, null, null);
        assertEquals(sf.getHomeTeamId(), finishedSf.getWinnerTeamId());

        Match finReady = matchService.getMatch(finBefore.getMatchId());
        assertEquals(MatchStatus.SCHEDULED, finReady.getStatus());
        assertEquals(finishedSf.getWinnerTeamId(), finReady.getHomeTeamId());
        assertEquals(byeTeamId, finReady.getAwayTeamId());

        // Play Final with penalties
        Match finishedFinal = matchService.recordResult(finReady.getMatchId(), 1, 1, 3, 5);
        assertEquals(byeTeamId, finishedFinal.getWinnerTeamId());

        Tournament completed = tournamentService.getTournament(tournament.getTournamentId());
        assertEquals(TournamentStatus.COMPLETED, completed.getStatus());
        assertEquals(byeTeamId, completed.getWinnerTeamId());

        assertEquals(ParticipationStatus.CHAMPION, statusOf(completed, byeTeamId));
        assertEquals(ParticipationStatus.ELIMINATED, statusOf(completed, sf.getHomeTeamId()));
        assertEquals(ParticipationStatus.ELIMINATED, statusOf(completed, sf.getAwayTeamId()));
    }

    @Test
    void recordMatchResult_fiveTeamKnockoutWithByes_advancesAndCompletes() {
        List<Integer> teamIds = createTeamIds(5);
        Tournament tournament = tournamentService.createTournament("Five Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 20));
        tournamentService.addParticipants(tournament.getTournamentId(), teamIds);
        Tournament confirmed = tournamentService.confirmTournament(tournament.getTournamentId());

        Match qf = confirmed.getMatches().get(0);
        Match sf1 = confirmed.getMatches().get(1);
        Match sf2 = confirmed.getMatches().get(2);
        Match fin = confirmed.getMatches().get(3);

        assertEquals(MatchStage.QUARTER_FINAL, qf.getStage());
        assertEquals(MatchStatus.PENDING_TEAMS, sf1.getStatus());
        assertEquals(MatchStatus.SCHEDULED, sf2.getStatus());

        // Win QF -> SF1 becomes SCHEDULED
        matchService.recordResult(qf.getMatchId(), 3, 0, null, null);
        Match sf1Ready = matchService.getMatch(sf1.getMatchId());
        assertEquals(MatchStatus.SCHEDULED, sf1Ready.getStatus());
        assertEquals(qf.getHomeTeamId(), sf1Ready.getHomeTeamId());

        // Finish both SFs -> Final becomes SCHEDULED
        matchService.recordResult(sf1Ready.getMatchId(), 1, 0, null, null);
        matchService.recordResult(sf2.getMatchId(), 0, 2, null, null);

        Match finReady = matchService.getMatch(fin.getMatchId());
        assertEquals(MatchStatus.SCHEDULED, finReady.getStatus());
        assertEquals(sf1Ready.getHomeTeamId(), finReady.getHomeTeamId());
        assertEquals(sf2.getAwayTeamId(), finReady.getAwayTeamId());

        // Finish Final -> champion crowned
        matchService.recordResult(finReady.getMatchId(), 4, 2, null, null);
        Tournament completed = tournamentService.getTournament(tournament.getTournamentId());
        assertEquals(TournamentStatus.COMPLETED, completed.getStatus());
        assertEquals(finReady.getHomeTeamId(), completed.getWinnerTeamId());
    }

    @Test
    void recordMatchResult_eightTeamKnockout_advancesWinnerAndEliminatesLoser() {
        List<Integer> teamIds = createTeamIds(8);
        Tournament tournament = tournamentService.createTournament("Eight Cup", TournamentFormat.KNOCKOUT, LocalDate.of(2026, 12, 20));
        tournamentService.addParticipants(tournament.getTournamentId(), teamIds);
        Tournament confirmed = tournamentService.confirmTournament(tournament.getTournamentId());

        assertEquals(7, confirmed.getMatches().size());
        Match qf1 = confirmed.getMatches().get(0);
        Match qf2 = confirmed.getMatches().get(1);

        matchService.recordResult(qf1.getMatchId(), 2, 0, null, null);
        matchService.recordResult(qf2.getMatchId(), 1, 3, null, null);

        Match sf1 = matchService.getMatch(qf1.getNextMatchId());
        assertEquals(MatchStatus.SCHEDULED, sf1.getStatus());
        assertEquals(qf1.getHomeTeamId(), sf1.getHomeTeamId());
        assertEquals(qf2.getAwayTeamId(), sf1.getAwayTeamId());

        Tournament afterQfs = tournamentService.getTournament(tournament.getTournamentId());
        assertEquals(ParticipationStatus.ELIMINATED, statusOf(afterQfs, qf1.getAwayTeamId()));
        assertEquals(ParticipationStatus.ELIMINATED, statusOf(afterQfs, qf2.getHomeTeamId()));
        assertEquals(ParticipationStatus.ACTIVE, statusOf(afterQfs, qf1.getHomeTeamId()));
    }

    @Test
    void recordLeagueMatches_withDraw_computesStandingsAndCrownsChampion() {
        List<Integer> teamIds = createTeamIds(3);
        Tournament tournament = tournamentService.createTournament("Mini League", TournamentFormat.LEAGUE, LocalDate.of(2026, 12, 20));
        tournamentService.addParticipants(tournament.getTournamentId(), teamIds);
        Tournament confirmed = tournamentService.confirmTournament(tournament.getTournamentId());
        assertEquals(3, confirmed.getMatches().size());

        // Match 1: home wins 2:0
        Match m1 = confirmed.getMatches().get(0);
        matchService.recordResult(m1.getMatchId(), 2, 0, null, null);
        // Match 2: draw 1:1
        Match m2 = confirmed.getMatches().get(1);
        Match m2Finished = matchService.recordResult(m2.getMatchId(), 1, 1, null, null);
        assertNull(m2Finished.getWinnerTeamId());
        // Still IN_PROGRESS until last match finishes
        assertEquals(TournamentStatus.IN_PROGRESS, tournamentService.getTournament(tournament.getTournamentId()).getStatus());

        // Match 3: away wins 0:1
        Match m3 = confirmed.getMatches().get(2);
        matchService.recordResult(m3.getMatchId(), 0, 1, null, null);

        TournamentService.TournamentBracketView view = tournamentService.getBracket(tournament.getTournamentId());
        assertEquals(TournamentStatus.COMPLETED, view.tournament().getStatus());
        List<LeagueStanding> standings = view.standings();
        assertEquals(3, standings.size());
        assertEquals(1, standings.getFirst().position());
        assertEquals(standings.getFirst().teamId(), view.tournament().getWinnerTeamId());
        assertEquals(ParticipationStatus.CHAMPION, statusOf(view.tournament(), standings.getFirst().teamId()));
    }

    private ParticipationStatus statusOf(Tournament tournament, int teamId) {
        return tournament.getParticipants().stream()
                .filter(p -> p.getTeamId() == teamId)
                .map(TournamentParticipant::getStatus)
                .findFirst()
                .orElseThrow();
    }
}
