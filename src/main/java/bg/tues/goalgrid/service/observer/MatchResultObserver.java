package bg.tues.goalgrid.service.observer;

import bg.tues.goalgrid.domain.model.Match;

public interface MatchResultObserver {
    void onMatchCompleted(Match completedMatch);
}
