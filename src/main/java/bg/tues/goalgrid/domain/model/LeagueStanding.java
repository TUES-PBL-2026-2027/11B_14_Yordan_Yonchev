package bg.tues.goalgrid.domain.model;

public record LeagueStanding(
        int tournamentId,
        int teamId,
        String teamName,
        int played,
        int wins,
        int draws,
        int losses,
        int goalsFor,
        int goalsAgainst,
        int goalDiff,
        int points,
        int position
) {
}
