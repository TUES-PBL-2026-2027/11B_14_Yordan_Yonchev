package bg.tues.goalgrid.domain.model;

import java.util.List;

public record TeamSelectionEvaluation(
        int selectedTeamCount,
        boolean oddTeamCount,
        boolean canConfirm,
        int byeCount,
        Integer targetBracketSize,
        List<SelectionWarning> warnings
) {
    public TeamSelectionEvaluation {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
