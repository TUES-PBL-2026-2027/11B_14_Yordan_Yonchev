package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.LeagueStanding;

public record LeagueStandingDto(
        int position,
        int teamId,
        String teamName,
        int played,
        int wins,
        int draws,
        int losses,
        int goalsFor,
        int goalsAgainst,
        int goalDiff,
        int points
) {
    public static LeagueStandingDto from(LeagueStanding standing) {
        return new LeagueStandingDto(
                standing.position(),
                standing.teamId(),
                standing.teamName(),
                standing.played(),
                standing.wins(),
                standing.draws(),
                standing.losses(),
                standing.goalsFor(),
                standing.goalsAgainst(),
                standing.goalDiff(),
                standing.points()
        );
    }
}
