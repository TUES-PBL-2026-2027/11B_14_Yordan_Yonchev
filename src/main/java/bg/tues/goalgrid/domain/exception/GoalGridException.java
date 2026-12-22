package bg.tues.goalgrid.domain.exception;

public class GoalGridException extends RuntimeException {
    public GoalGridException(String message) {
        super(message);
    }

    public GoalGridException(String message, Throwable cause) {
        super(message, cause);
    }
}
