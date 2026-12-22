package bg.tues.goalgrid.domain.model;

public record SelectionWarning(
        String code,
        String severity,
        String message,
        int byeCount
) {
}
