package bg.tues.goalgrid.web.dto;

public record MatchResultRequestDto(
        Integer homeScore,
        Integer awayScore,
        Integer penaltyHomeScore,
        Integer penaltyAwayScore
) {
}
