package bg.tues.goalgrid.web.handler;

import bg.tues.goalgrid.domain.exception.DuplicateEntityException;
import bg.tues.goalgrid.domain.exception.EntityInUseException;
import bg.tues.goalgrid.domain.exception.EntityNotFoundException;
import bg.tues.goalgrid.domain.exception.InvalidStateException;
import bg.tues.goalgrid.domain.exception.ValidationException;
import bg.tues.goalgrid.web.JsonMapper;
import bg.tues.goalgrid.web.dto.ApiErrorDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public abstract class BaseHttpHandler implements HttpHandler {
    private static final Logger LOGGER = Logger.getLogger(BaseHttpHandler.class.getName());
    protected final ObjectMapper objectMapper = JsonMapper.instance();

    @Override
    public final void handle(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange.getResponseHeaders());
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        try {
            handleRequest(exchange);
        } catch (IllegalArgumentException ex) {
            sendError(exchange, 400, "Bad Request", ex.getMessage());
        } catch (JsonProcessingException ex) {
            sendError(exchange, 400, "Bad Request", "Невалиден JSON формат на заявката.");
        } catch (EntityNotFoundException ex) {
            sendError(exchange, 404, "Not Found", ex.getMessage());
        } catch (DuplicateEntityException | EntityInUseException | InvalidStateException ex) {
            sendError(exchange, 409, "Conflict", ex.getMessage());
        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE, "Unhandled error processing " + exchange.getRequestMethod() + " " + exchange.getRequestURI(), ex);
            sendError(exchange, 500, "Internal Server Error", "Възникна вътрешна сървърна грешка.");
        } finally {
            exchange.close();
        }
    }

    protected abstract void handleRequest(HttpExchange exchange) throws IOException;

    protected void addCorsHeaders(Headers headers) {
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type, Accept");
    }

    protected <T> T readJson(HttpExchange exchange, Class<T> type) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            byte[] body = in.readAllBytes();
            if (body.length == 0) {
                throw new ValidationException("Тялото на заявката не може да бъде празно.");
            }
            return objectMapper.readValue(body, type);
        }
    }

    protected void sendJson(HttpExchange exchange, int statusCode, Object payload) throws IOException {
        byte[] bytes = objectMapper.writeValueAsBytes(payload);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    protected void sendNoContent(HttpExchange exchange) throws IOException {
        exchange.sendResponseHeaders(204, -1);
    }

    protected void sendError(HttpExchange exchange, int statusCode, String error, String message) throws IOException {
        sendJson(exchange, statusCode, ApiErrorDto.of(statusCode, error, message));
    }

    protected int parsePositiveInt(String raw, String fieldName) {
        try {
            int value = Integer.parseInt(raw);
            if (value < 1) {
                throw new ValidationException("Полето '" + fieldName + "' трябва да е положително число.");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ValidationException("Невалидна числова стойност за '" + fieldName + "': " + raw);
        }
    }

    protected int parseNonNegativeInt(String raw, String fieldName) {
        try {
            int value = Integer.parseInt(raw);
            if (value < 0) {
                throw new ValidationException("Полето '" + fieldName + "' не може да бъде отрицателно.");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new ValidationException("Невалидна числова стойност за '" + fieldName + "': " + raw);
        }
    }

    protected Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> params = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                params.put(key, value);
            }
        }
        return params;
    }

    protected String normalizePath(HttpExchange exchange) {
        String path = exchange.getRequestURI().getPath();
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }
}
