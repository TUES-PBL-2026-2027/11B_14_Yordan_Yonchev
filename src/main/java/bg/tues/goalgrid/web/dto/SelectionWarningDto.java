package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.SelectionWarning;

public record SelectionWarningDto(
        String code,
        String severity,
        String message,
        int byeCount
) {
    public static SelectionWarningDto from(SelectionWarning warning) {
        return new SelectionWarningDto(
                warning.code(),
                warning.severity(),
                warning.message(),
                warning.byeCount()
        );
    }
}
