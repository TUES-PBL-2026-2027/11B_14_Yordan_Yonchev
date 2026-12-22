package bg.tues.goalgrid;

import bg.tues.goalgrid.config.AppConfig;
import bg.tues.goalgrid.data.postgres.DatabaseConnectionFactory;
import bg.tues.goalgrid.data.postgres.PostgresMatchRepository;
import bg.tues.goalgrid.data.postgres.PostgresTeamRepository;
import bg.tues.goalgrid.data.postgres.PostgresTournamentRepository;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.repository.MatchRepository;
import bg.tues.goalgrid.domain.repository.TeamRepository;
import bg.tues.goalgrid.domain.repository.TournamentRepository;
import bg.tues.goalgrid.domain.strategy.KnockoutStrategy;
import bg.tues.goalgrid.domain.strategy.RoundRobinLeagueStrategy;
import bg.tues.goalgrid.domain.strategy.TournamentFormatStrategy;
import bg.tues.goalgrid.service.MatchService;
import bg.tues.goalgrid.service.TeamService;
import bg.tues.goalgrid.service.TournamentService;
import bg.tues.goalgrid.service.observer.BracketProgressionObserver;
import bg.tues.goalgrid.service.observer.MatchResultObserver;
import bg.tues.goalgrid.service.observer.TournamentCompletionObserver;
import bg.tues.goalgrid.web.GoalGridHttpServer;
import bg.tues.goalgrid.web.handler.HealthHttpHandler;
import bg.tues.goalgrid.web.handler.MatchHttpHandler;
import bg.tues.goalgrid.web.handler.TeamHttpHandler;
import bg.tues.goalgrid.web.handler.TournamentHttpHandler;

import java.io.IOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Composition Root for the GoalGrid backend (Constructor Injection wiring).
 */
public final class AppMain {
    private static final Logger LOGGER = Logger.getLogger(AppMain.class.getName());

    private AppMain() {
    }

    public static void main(String[] args) throws IOException {
        AppConfig config = AppConfig.fromEnvironment();

        // Data layer (PostgreSQL 18 via JDBC)
        DatabaseConnectionFactory connectionFactory = new DatabaseConnectionFactory(
                config.dbUrl(),
                config.dbUser(),
                config.dbPassword()
        );
        TeamRepository teamRepository = new PostgresTeamRepository(connectionFactory);
        TournamentRepository tournamentRepository = new PostgresTournamentRepository(connectionFactory);
        MatchRepository matchRepository = new PostgresMatchRepository(connectionFactory);

        // Domain strategies
        Map<TournamentFormat, TournamentFormatStrategy> strategies = new EnumMap<>(TournamentFormat.class);
        strategies.put(TournamentFormat.KNOCKOUT, new KnockoutStrategy());
        strategies.put(TournamentFormat.LEAGUE, new RoundRobinLeagueStrategy());

        // Match completion observers
        List<MatchResultObserver> observers = List.of(
                new BracketProgressionObserver(matchRepository, tournamentRepository),
                new TournamentCompletionObserver(matchRepository, tournamentRepository)
        );

        // Service layer
        TeamService teamService = new TeamService(teamRepository);
        TournamentService tournamentService = new TournamentService(
                tournamentRepository,
                teamRepository,
                matchRepository,
                strategies
        );
        MatchService matchService = new MatchService(
                matchRepository,
                tournamentRepository,
                strategies,
                observers
        );

        // Presentation layer (HTTP handlers)
        GoalGridHttpServer server = new GoalGridHttpServer(
                config.serverPort(),
                new HealthHttpHandler(connectionFactory::isHealthy),
                new TeamHttpHandler(teamService, config.uploadDir()),
                new TournamentHttpHandler(tournamentService),
                new MatchHttpHandler(matchService, teamRepository)
        );

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOGGER.info("Shutting down GoalGrid backend server...");
            server.stop();
        }));

        server.start();
        LOGGER.info("GoalGrid backend listening on port " + server.getPort());
    }
}
