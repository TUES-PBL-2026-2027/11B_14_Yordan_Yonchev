package bg.tues.goalgrid.web.dto;

import java.util.List;

public record AddTeamsRequestDto(
        List<Integer> teamIds
) {
}
