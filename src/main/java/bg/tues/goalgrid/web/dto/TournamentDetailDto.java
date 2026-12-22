package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.Match;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;
import bg.tues.goalgrid.domain.model.Tournament;
import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record TournamentDetailDto(
        Integer tournamentId,
        String name,
        TournamentFormat format,
        TournamentStatus status,
        LocalDate startDate,
        Integer winnerTeamId,
        String winnerTeamName,
        OffsetDateTime createdAt,
        List<ParticipantDto> participants,
        List<MatchDto> matches,
        TeamSelectionEvaluationDto selectionEvaluation
) {
    public static TournamentDetailDto from(
            Tournament tournament,
            Map<Integer, Team> teamsById,
            TeamSelectionEvaluation evaluation
    ) {
        Map<Integer, Match> matchesById = new LinkedHashMap<>();
        for (Match m : tournament.getMatches()) {
            if (m.getMatchId() != null) {
                matchesById.put(m.getMatchId(), m);
            }
        }
        String winnerName = tournament.getWinnerTeamId() != null && teamsById.containsKey(tournament.getWinnerTeamId())
                ? teamsById.get(tournament.getWinnerTeamId()).getName()
                : null;
        List<ParticipantDto> participantDtos = tournament.getParticipants().stream()
                .map(p -> ParticipantDto.from(p, teamsById.get(p.getTeamId())))
                .toList();
        List<MatchDto> matchDtos = tournament.getMatches().stream()
                .map(m -> MatchDto.from(m, teamsById, matchesById))
                .toList();

        return new TournamentDetailDto(
                tournament.getTournamentId(),
                tournament.getName(),
                tournament.getFormat(),
                tournament.getStatus(),
                tournament.getStartDate(),
                tournament.getWinnerTeamId(),
                winnerName,
                tournament.getCreatedAt(),
                participantDtos,
                matchDtos,
                TeamSelectionEvaluationDto.from(evaluation)
        );
    }
}
