package bg.tues.goalgrid.web.handler;

import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.repository.TeamRepository;
import bg.tues.goalgrid.service.MatchService;
import bg.tues.goalgrid.web.dto.MatchDto;
import bg.tues.goalgrid.web.dto.MatchResultRequestDto;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MatchHttpHandler extends BaseHttpHandler {
    private static final Pattern MATCH_ID = Pattern.compile("^/api/matches/(\\d+)$");
    private static final Pattern MATCH_RESULT = Pattern.compile("^/api/matches/(\\d+)/result$");

    private final MatchService matchService;
    private final TeamRepository teamRepository;

    public MatchHttpHandler(MatchService matchService, TeamRepository teamRepository) {
        this.matchService = matchService;
        this.teamRepository = teamRepository;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String path = normalizePath(exchange);

        Matcher resultMatcher = MATCH_RESULT.matcher(path);
        if (resultMatcher.matches()) {
            if (!"PATCH".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само PATCH заявка.");
                return;
            }
            int matchId = parsePositiveInt(resultMatcher.group(1), "id");
            MatchResultRequestDto req = readJson(exchange, MatchResultRequestDto.class);
            if (req.homeScore() == null || req.awayScore() == null) {
                throw new ValidationException("Резултатите homeScore и awayScore са задължителни.");
            }
            Match updated = matchService.recordResult(
                    matchId,
                    req.homeScore(),
                    req.awayScore(),
                    req.penaltyHomeScore(),
                    req.penaltyAwayScore()
            );
            sendJson(exchange, 200, toMatchDto(updated));
            return;
        }

        Matcher idMatcher = MATCH_ID.matcher(path);
        if (idMatcher.matches()) {
            if (!"GET".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само GET заявка.");
                return;
            }
            int matchId = parsePositiveInt(idMatcher.group(1), "id");
            sendJson(exchange, 200, toMatchDto(matchService.getMatch(matchId)));
            return;
        }

        sendError(exchange, 404, "Not Found", "Непознат адрес: " + path);
    }

    private MatchDto toMatchDto(Match match) {
        List<Integer> teamIds = new ArrayList<>();
        if (match.getHomeTeamId() != null) teamIds.add(match.getHomeTeamId());
        if (match.getAwayTeamId() != null) teamIds.add(match.getAwayTeamId());
        Map<Integer, Team> teamsById = new LinkedHashMap<>();
        if (!teamIds.isEmpty()) {
            for (Team team : teamRepository.findByIds(teamIds)) {
                teamsById.put(team.getTeamId(), team);
            }
        }
        return MatchDto.from(match, teamsById, Map.of());
    }
}
