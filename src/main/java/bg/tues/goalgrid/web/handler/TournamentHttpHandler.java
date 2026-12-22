package bg.tues.goalgrid.web.handler;

import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.service.TournamentService;
import bg.tues.goalgrid.service.TournamentService.TournamentBracketView;
import bg.tues.goalgrid.web.dto.AddTeamsRequestDto;
import bg.tues.goalgrid.web.dto.BracketResponseDto;
import bg.tues.goalgrid.web.dto.LeagueStandingDto;
import bg.tues.goalgrid.web.dto.MatchDto;
import bg.tues.goalgrid.web.dto.ParticipantDto;
import bg.tues.goalgrid.web.dto.TeamSelectionEvaluationDto;
import bg.tues.goalgrid.web.dto.TournamentDetailDto;
import bg.tues.goalgrid.web.dto.TournamentRequestDto;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TournamentHttpHandler extends BaseHttpHandler {
    private static final Pattern TOURNAMENT_ID = Pattern.compile("^/api/tournaments/(\\d+)$");
    private static final Pattern TOURNAMENT_TEAMS = Pattern.compile("^/api/tournaments/(\\d+)/teams$");
    private static final Pattern TOURNAMENT_TEAM_ITEM = Pattern.compile("^/api/tournaments/(\\d+)/teams/(\\d+)$");
    private static final Pattern TOURNAMENT_WARNING = Pattern.compile("^/api/tournaments/(\\d+)/selection-warning$");
    private static final Pattern TOURNAMENT_CONFIRM = Pattern.compile("^/api/tournaments/(\\d+)/confirm$");
    private static final Pattern TOURNAMENT_BRACKET = Pattern.compile("^/api/tournaments/(\\d+)/bracket$");

    private final TournamentService tournamentService;

    public TournamentHttpHandler(TournamentService tournamentService) {
        this.tournamentService = tournamentService;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String path = normalizePath(exchange);

        if ("/api/tournaments".equals(path)) {
            switch (method) {
                case "GET" -> {
                    List<TournamentDetailDto> list = tournamentService.listTournaments().stream()
                            .map(this::toDetailDto)
                            .toList();
                    sendJson(exchange, 200, list);
                }
                case "POST" -> {
                    TournamentRequestDto req = readJson(exchange, TournamentRequestDto.class);
                    TournamentFormat format = parseFormat(req.format());
                    Tournament created = tournamentService.createTournament(req.name(), format, req.startDate());
                    sendJson(exchange, 201, toDetailDto(created));
                }
                default -> sendError(exchange, 405, "Method Not Allowed", "Неподдържан HTTP метод: " + method);
            }
            return;
        }

        if ("/api/tournaments/validate-selection".equals(path)) {
            if (!"GET".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само GET заявка.");
                return;
            }
            Map<String, String> query = parseQueryParams(exchange.getRequestURI().getRawQuery());
            TournamentFormat format = parseFormat(query.get("format"));
            String teamCountRaw = query.get("teamCount");
            if (teamCountRaw == null) {
                throw new ValidationException("Параметърът 'teamCount' е задължителен.");
            }
            int teamCount = parseNonNegativeInt(teamCountRaw, "teamCount");
            TeamSelectionEvaluation evaluation = tournamentService.evaluateSelectionForFormat(format, teamCount);
            sendJson(exchange, 200, TeamSelectionEvaluationDto.from(evaluation));
            return;
        }

        Matcher warningMatcher = TOURNAMENT_WARNING.matcher(path);
        if (warningMatcher.matches()) {
            if (!"GET".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само GET заявка.");
                return;
            }
            int tournamentId = parsePositiveInt(warningMatcher.group(1), "id");
            Map<String, String> query = parseQueryParams(exchange.getRequestURI().getRawQuery());
            Integer overrideCount = null;
            if (query.containsKey("teamCount")) {
                overrideCount = parseNonNegativeInt(query.get("teamCount"), "teamCount");
            }
            TeamSelectionEvaluation evaluation = tournamentService.evaluateSelection(tournamentId, overrideCount);
            sendJson(exchange, 200, TeamSelectionEvaluationDto.from(evaluation));
            return;
        }

        Matcher confirmMatcher = TOURNAMENT_CONFIRM.matcher(path);
        if (confirmMatcher.matches()) {
            if (!"POST".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само POST заявка.");
                return;
            }
            int tournamentId = parsePositiveInt(confirmMatcher.group(1), "id");
            Tournament confirmed = tournamentService.confirmTournament(tournamentId);
            sendJson(exchange, 200, toDetailDto(confirmed));
            return;
        }

        Matcher bracketMatcher = TOURNAMENT_BRACKET.matcher(path);
        if (bracketMatcher.matches()) {
            if (!"GET".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само GET заявка.");
                return;
            }
            int tournamentId = parsePositiveInt(bracketMatcher.group(1), "id");
            TournamentBracketView view = tournamentService.getBracket(tournamentId);
            sendJson(exchange, 200, toBracketDto(view));
            return;
        }

        Matcher teamItemMatcher = TOURNAMENT_TEAM_ITEM.matcher(path);
        if (teamItemMatcher.matches()) {
            if (!"DELETE".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само DELETE заявка.");
                return;
            }
            int tournamentId = parsePositiveInt(teamItemMatcher.group(1), "id");
            int teamId = parsePositiveInt(teamItemMatcher.group(2), "teamId");
            Tournament updated = tournamentService.removeParticipant(tournamentId, teamId);
            sendJson(exchange, 200, toDetailDto(updated));
            return;
        }

        Matcher teamsMatcher = TOURNAMENT_TEAMS.matcher(path);
        if (teamsMatcher.matches()) {
            int tournamentId = parsePositiveInt(teamsMatcher.group(1), "id");
            switch (method) {
                case "POST" -> {
                    AddTeamsRequestDto req = readJson(exchange, AddTeamsRequestDto.class);
                    Tournament updated = tournamentService.addParticipants(tournamentId, req.teamIds());
                    sendJson(exchange, 200, toDetailDto(updated));
                }
                case "PUT" -> {
                    AddTeamsRequestDto req = readJson(exchange, AddTeamsRequestDto.class);
                    Tournament updated = tournamentService.replaceParticipants(tournamentId, req.teamIds());
                    sendJson(exchange, 200, toDetailDto(updated));
                }
                default -> sendError(exchange, 405, "Method Not Allowed", "Неподдържан HTTP метод: " + method);
            }
            return;
        }

        Matcher idMatcher = TOURNAMENT_ID.matcher(path);
        if (idMatcher.matches()) {
            int tournamentId = parsePositiveInt(idMatcher.group(1), "id");
            switch (method) {
                case "GET" -> sendJson(exchange, 200, toDetailDto(tournamentService.getTournament(tournamentId)));
                case "DELETE" -> {
                    tournamentService.deleteTournament(tournamentId);
                    sendNoContent(exchange);
                }
                default -> sendError(exchange, 405, "Method Not Allowed", "Неподдържан HTTP метод: " + method);
            }
            return;
        }

        sendError(exchange, 404, "Not Found", "Непознат адрес: " + path);
    }

    private TournamentDetailDto toDetailDto(Tournament tournament) {
        Map<Integer, Team> teamsById = tournamentService.loadTeamsMapForTournament(tournament);
        TeamSelectionEvaluation evaluation = tournamentService.evaluateSelection(tournament);
        return TournamentDetailDto.from(tournament, teamsById, evaluation);
    }

    private BracketResponseDto toBracketDto(TournamentBracketView view) {
        Tournament tournament = view.tournament();
        Map<Integer, Team> teamsById = view.teamsById();
        Map<Integer, Match> matchesById = new LinkedHashMap<>();
        for (Match match : view.matches()) {
            if (match.getMatchId() != null) {
                matchesById.put(match.getMatchId(), match);
            }
        }
        String winnerName = tournament.getWinnerTeamId() != null && teamsById.containsKey(tournament.getWinnerTeamId())
                ? teamsById.get(tournament.getWinnerTeamId()).getName()
                : null;
        List<ParticipantDto> participantDtos = tournament.getParticipants().stream()
                .map(p -> ParticipantDto.from(p, teamsById.get(p.getTeamId())))
                .toList();
        List<MatchDto> matchDtos = view.matches().stream()
                .map(m -> MatchDto.from(m, teamsById, matchesById))
                .toList();
        List<LeagueStandingDto> standingDtos = view.standings().stream()
                .map(LeagueStandingDto::from)
                .toList();

        return new BracketResponseDto(
                tournament.getTournamentId(),
                tournament.getName(),
                tournament.getFormat(),
                tournament.getStatus(),
                tournament.getStartDate(),
                tournament.getWinnerTeamId(),
                winnerName,
                participantDtos,
                matchDtos,
                standingDtos,
                TeamSelectionEvaluationDto.from(view.selectionEvaluation())
        );
    }

    private TournamentFormat parseFormat(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ValidationException("Форматът на турнира е задължителен (KNOCKOUT или LEAGUE).");
        }
        try {
            return TournamentFormat.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Невалиден формат на турнира: " + raw + ". Позволени: KNOCKOUT, LEAGUE.");
        }
    }
}
