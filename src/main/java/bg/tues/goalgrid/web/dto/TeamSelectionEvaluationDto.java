package bg.tues.goalgrid.web.dto;

import bg.tues.goalgrid.domain.model.TeamSelectionEvaluation;

import java.util.List;

public record TeamSelectionEvaluationDto(
        int selectedTeamCount,
        boolean oddTeamCount,
        boolean canConfirm,
        int byeCount,
        Integer targetBracketSize,
        List<SelectionWarningDto> warnings
) {
    public static TeamSelectionEvaluationDto from(TeamSelectionEvaluation evaluation) {
        return new TeamSelectionEvaluationDto(
                evaluation.selectedTeamCount(),
                evaluation.oddTeamCount(),
                evaluation.canConfirm(),
                evaluation.byeCount(),
                evaluation.targetBracketSize(),
                evaluation.warnings().stream().map(SelectionWarningDto::from).toList()
        );
    }
}
