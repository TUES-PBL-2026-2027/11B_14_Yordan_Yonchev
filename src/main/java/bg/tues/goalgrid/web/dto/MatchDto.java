package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.MatchSlot;
import bg.tues.goalgrid.domain.model.MatchStage;
import bg.tues.goalgrid.domain.model.MatchStatus;
import bg.tues.goalgrid.domain.model.Team;

import java.time.OffsetDateTime;
import java.util.Map;

public record MatchDto(
        Integer matchId,
        int tournamentId,
        MatchStage stage,
        int roundNumber,
        int bracketPosition,
        Integer homeTeamId,
        String homeTeamName,
        Integer awayTeamId,
        String awayTeamName,
        OffsetDateTime matchDate,
        MatchStatus status,
        Integer homeScore,
        Integer awayScore,
        Integer penaltyHomeScore,
        Integer penaltyAwayScore,
        Integer winnerTeamId,
        String winnerTeamName,
        Integer nextMatchId,
        MatchStage nextMatchStage,
        MatchSlot nextMatchSlot,
        boolean hasByeSlot
) {
    public static MatchDto from(Match match, Map<Integer, Team> teamsById, Map<Integer, Match> matchesById) {
        String homeName = resolveTeamName(match.getHomeTeamId(), teamsById);
        String awayName = resolveTeamName(match.getAwayTeamId(), teamsById);
        String winnerName = resolveTeamName(match.getWinnerTeamId(), teamsById);
        MatchStage nextStage = null;
        if (match.getNextMatchId() != null && matchesById != null) {
            Match next = matchesById.get(match.getNextMatchId());
            if (next != null) {
                nextStage = next.getStage();
            }
        }
        return new MatchDto(
                match.getMatchId(),
                match.getTournamentId(),
                match.getStage(),
                match.getRoundNumber(),
                match.getBracketPosition(),
                match.getHomeTeamId(),
                homeName,
                match.getAwayTeamId(),
                awayName,
                match.getMatchDate(),
                match.getStatus(),
                match.getHomeScore(),
                match.getAwayScore(),
                match.getPenaltyHomeScore(),
                match.getPenaltyAwayScore(),
                match.getWinnerTeamId(),
                winnerName,
                match.getNextMatchId(),
                nextStage,
                match.getNextMatchSlot(),
                match.hasByeSlotWaiting()
        );
    }

    private static String resolveTeamName(Integer teamId, Map<Integer, Team> teamsById) {
        if (teamId == null || teamsById == null) {
            return null;
        }
        Team team = teamsById.get(teamId);
        return team != null ? team.getName() : null;
    }
}
