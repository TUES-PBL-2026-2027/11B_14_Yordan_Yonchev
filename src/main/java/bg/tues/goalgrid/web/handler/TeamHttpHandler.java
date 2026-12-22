package bg.tues.goalgrid.web.handler;

import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.service.TeamService;
import bg.tues.goalgrid.web.dto.TeamDto;
import bg.tues.goalgrid.web.dto.TeamRequestDto;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TeamHttpHandler extends BaseHttpHandler {
    private static final int MAX_EMBLEM_BYTES = 2 * 1024 * 1024;
    private static final Pattern TEAM_ID_PATTERN = Pattern.compile("^/api/teams/(\\d+)$");
    private static final Pattern TEAM_EMBLEM_PATTERN = Pattern.compile("^/api/teams/(\\d+)/emblem$");
    private static final Pattern UPLOAD_FILE_PATTERN = Pattern.compile("^/api/uploads/([a-zA-Z0-9._-]+)$");

    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/png", ".png",
            "image/jpeg", ".jpg",
            "image/jpg", ".jpg",
            "image/webp", ".webp",
            "image/svg+xml", ".svg"
    );

    private final TeamService teamService;
    private final Path uploadDir;

    public TeamHttpHandler(TeamService teamService, Path uploadDir) {
        this.teamService = teamService;
        this.uploadDir = uploadDir.toAbsolutePath().normalize();
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String path = normalizePath(exchange);

        if ("/api/teams".equals(path)) {
            switch (method) {
                case "GET" -> {
                    List<TeamDto> teams = teamService.listTeams().stream().map(TeamDto::from).toList();
                    sendJson(exchange, 200, teams);
                }
                case "POST" -> {
                    TeamRequestDto req = readJson(exchange, TeamRequestDto.class);
                    int foundedYear = requireFoundedYear(req.foundedYear());
                    Team created = teamService.createTeam(req.name(), foundedYear, req.emblemUrl(), req.coachName());
                    sendJson(exchange, 201, TeamDto.from(created));
                }
                default -> sendError(exchange, 405, "Method Not Allowed", "Неподдържан HTTP метод: " + method);
            }
            return;
        }

        Matcher emblemMatcher = TEAM_EMBLEM_PATTERN.matcher(path);
        if (emblemMatcher.matches()) {
            if (!"POST".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само POST заявка за качване на емблема.");
                return;
            }
            int teamId = parsePositiveInt(emblemMatcher.group(1), "id");
            handleEmblemUpload(exchange, teamId);
            return;
        }

        Matcher uploadMatcher = UPLOAD_FILE_PATTERN.matcher(path);
        if (uploadMatcher.matches()) {
            if (!"GET".equals(method)) {
                sendError(exchange, 405, "Method Not Allowed", "Поддържа се само GET заявка.");
                return;
            }
            serveUploadedFile(exchange, uploadMatcher.group(1));
            return;
        }

        Matcher idMatcher = TEAM_ID_PATTERN.matcher(path);
        if (idMatcher.matches()) {
            int teamId = parsePositiveInt(idMatcher.group(1), "id");
            switch (method) {
                case "GET" -> sendJson(exchange, 200, TeamDto.from(teamService.getTeam(teamId)));
                case "PUT" -> {
                    TeamRequestDto req = readJson(exchange, TeamRequestDto.class);
                    int foundedYear = requireFoundedYear(req.foundedYear());
                    Team updated = teamService.updateTeam(teamId, req.name(), foundedYear, req.emblemUrl(), req.coachName());
                    sendJson(exchange, 200, TeamDto.from(updated));
                }
                case "DELETE" -> {
                    teamService.deleteTeam(teamId);
                    sendNoContent(exchange);
                }
                default -> sendError(exchange, 405, "Method Not Allowed", "Неподдържан HTTP метод: " + method);
            }
            return;
        }

        sendError(exchange, 404, "Not Found", "Непознат адрес: " + path);
    }

    private void handleEmblemUpload(HttpExchange exchange, int teamId) throws IOException {
        // Verify team exists before writing file
        teamService.getTeam(teamId);

        String rawContentType = exchange.getRequestHeaders().getFirst("Content-Type");
        String contentType = rawContentType != null ? rawContentType.split(";")[0].trim().toLowerCase() : "";
        String extension = ALLOWED_CONTENT_TYPES.get(contentType);
        if (extension == null) {
            throw new ValidationException("Неподдържан тип изображение. Разрешени: PNG, JPEG, WEBP, SVG.");
        }

        byte[] data;
        try (InputStream in = exchange.getRequestBody()) {
            data = in.readNBytes(MAX_EMBLEM_BYTES + 1);
        }
        if (data.length == 0) {
            throw new ValidationException("Каченият файл е празен.");
        }
        if (data.length > MAX_EMBLEM_BYTES) {
            throw new ValidationException("Размерът на емблемата не може да надвишава 2 MB.");
        }

        Files.createDirectories(uploadDir);
        String filename = "team-" + teamId + "-" + UUID.randomUUID().toString().substring(0, 8) + extension;
        Path target = uploadDir.resolve(filename).normalize();
        if (!target.startsWith(uploadDir)) {
            throw new ValidationException("Невалидно име на файл.");
        }
        Files.write(target, data);

        Team updated = teamService.updateEmblemUrl(teamId, "/api/uploads/" + filename);
        sendJson(exchange, 200, TeamDto.from(updated));
    }

    private void serveUploadedFile(HttpExchange exchange, String filename) throws IOException {
        Path file = uploadDir.resolve(filename).normalize();
        if (!file.startsWith(uploadDir) || !Files.isRegularFile(file)) {
            throw new EntityNotFoundException("Файлът не е намерен.");
        }
        String contentType = detectContentType(filename);
        byte[] bytes = Files.readAllBytes(file);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private String detectContentType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    private int requireFoundedYear(Integer foundedYear) {
        if (foundedYear == null) {
            throw new ValidationException("Годината на създаване е задължителна.");
        }
        return foundedYear;
    }
}
