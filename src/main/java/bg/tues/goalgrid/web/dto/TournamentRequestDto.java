package bg.tues.goalgrid.web.dto;

import java.time.LocalDate;

public record TournamentRequestDto(
        String name,
        String format,
        LocalDate startDate
) {
}
