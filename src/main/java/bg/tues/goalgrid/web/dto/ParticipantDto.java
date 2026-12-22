package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.ParticipationStatus;
import bg.tues.goalgrid.domain.model.Team;
import bg.tues.goalgrid.domain.model.TournamentParticipant;

public record ParticipantDto(
        int teamId,
        String teamName,
        String emblemUrl,
        ParticipationStatus status
) {
    public static ParticipantDto from(TournamentParticipant participant, Team team) {
        return new ParticipantDto(
                participant.getTeamId(),
                team != null ? team.getName() : null,
                team != null ? team.getEmblemUrl() : null,
                participant.getStatus()
        );
    }
}
