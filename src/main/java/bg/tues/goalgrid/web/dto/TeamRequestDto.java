package bg.tues.goalgrid.web.dto;

public record TeamRequestDto(
        String name,
        Integer foundedYear,
        String emblemUrl,
        String coachName
) {
}
