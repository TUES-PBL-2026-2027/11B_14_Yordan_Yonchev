package bg.tues.goalgrid.domain.state;

import bg.tues.goalgrid.domain.model.TournamentStatus;

public final class TournamentStateFactory {
    private TournamentStateFactory() {
    }

    public static TournamentState fromStatus(TournamentStatus status) {
        return switch (status) {
            case DRAFT -> new DraftState();
            case IN_PROGRESS -> new InProgressState();
            case COMPLETED -> new CompletedState();
        };
    }
}
