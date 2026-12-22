package bg.tues.goalgrid.web;

import bg.tues.goalgrid.web.handler.HealthHttpHandler;
import bg.tues.goalgrid.web.handler.MatchHttpHandler;
import bg.tues.goalgrid.web.handler.TeamHttpHandler;
import bg.tues.goalgrid.web.handler.TournamentHttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class GoalGridHttpServer {
    private final HttpServer server;
    private final int port;

    public GoalGridHttpServer(
            int port,
            HealthHttpHandler healthHandler,
            TeamHttpHandler teamHandler,
            TournamentHttpHandler tournamentHandler,
            MatchHttpHandler matchHandler
    ) throws IOException {
        this.port = port;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        this.server.createContext("/api/health", healthHandler);
        this.server.createContext("/api/teams", teamHandler);
        this.server.createContext("/api/uploads", teamHandler);
        this.server.createContext("/api/tournaments", tournamentHandler);
        this.server.createContext("/api/matches", matchHandler);
        this.server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(2);
    }

    public int getPort() {
        return port;
    }
}
