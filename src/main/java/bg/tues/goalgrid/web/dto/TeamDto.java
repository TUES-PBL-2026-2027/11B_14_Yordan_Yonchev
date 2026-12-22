package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.Team;

import java.time.OffsetDateTime;

public record TeamDto(
        Integer teamId,
        String name,
        int foundedYear,
        String emblemUrl,
        String coachName,
        OffsetDateTime createdAt
) {
    public static TeamDto from(Team team) {
        return new TeamDto(
                team.getTeamId(),
                team.getName(),
                team.getFoundedYear(),
                team.getEmblemUrl(),
                team.getCoachName(),
                team.getCreatedAt()
        );
    }
}
