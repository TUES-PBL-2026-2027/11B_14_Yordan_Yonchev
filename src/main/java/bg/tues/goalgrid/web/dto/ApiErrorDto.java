package bg.tues.goalgrid.web.dto;

import java.time.OffsetDateTime;

public record ApiErrorDto(
        int status,
        String error,
        String message,
        OffsetDateTime timestamp
) {
    public static ApiErrorDto of(int status, String error, String message) {
        return new ApiErrorDto(status, error, message, OffsetDateTime.now());
    }
}
