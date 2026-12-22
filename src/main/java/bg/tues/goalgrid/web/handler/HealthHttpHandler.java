package bg.tues.goalgrid.web.handler;

import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

public class HealthHttpHandler extends BaseHttpHandler {
    private final BooleanSupplier dbHealthCheck;

    public HealthHttpHandler(BooleanSupplier dbHealthCheck) {
        this.dbHealthCheck = dbHealthCheck;
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendError(exchange, 405, "Method Not Allowed", "Поддържа се само GET заявка.");
            return;
        }
        boolean dbUp = dbHealthCheck.getAsBoolean();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", dbUp ? "UP" : "DEGRADED");
        body.put("database", dbUp ? "UP" : "DOWN");
        sendJson(exchange, dbUp ? 200 : 503, body);
    }
}
