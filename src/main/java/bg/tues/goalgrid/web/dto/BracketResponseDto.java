package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.TournamentFormat;
import bg.tues.goalgrid.domain.model.TournamentStatus;

import java.time.LocalDate;
import java.util.List;

public record BracketResponseDto(
        Integer tournamentId,
        String tournamentName,
        TournamentFormat format,
        TournamentStatus status,
        LocalDate startDate,
        Integer winnerTeamId,
        String winnerTeamName,
        List<ParticipantDto> participants,
        List<MatchDto> matches,
        List<LeagueStandingDto> standings,
        TeamSelectionEvaluationDto selectionEvaluation
) {
}
