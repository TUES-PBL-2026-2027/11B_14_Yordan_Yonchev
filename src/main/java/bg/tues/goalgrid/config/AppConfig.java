package bg.tues.goalgrid.config;

import java.nio.file.Path;

public record AppConfig(
        String dbUrl,
        String dbUser,
        String dbPassword,
        int serverPort,
        Path uploadDir
) {
    public static AppConfig fromEnvironment() {
        String dbUrl = envOrDefault("DB_URL", "jdbc:postgresql://localhost:5432/goalgrid");
        String dbUser = envOrDefault("DB_USER", "postgres");
        String dbPassword = envOrDefault("DB_PASSWORD", "postgres");
        int serverPort = Integer.parseInt(envOrDefault("SERVER_PORT", "8080"));
        Path uploadDir = Path.of(envOrDefault("UPLOAD_DIR", "uploads")).toAbsolutePath().normalize();
        return new AppConfig(dbUrl, dbUser, dbPassword, serverPort, uploadDir);
    }

    private static String envOrDefault(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value == null || value.isBlank()) ? defaultValue : value.trim();
    }
}
