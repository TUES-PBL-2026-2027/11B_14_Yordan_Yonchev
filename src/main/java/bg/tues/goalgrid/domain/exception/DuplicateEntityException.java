package bg.tues.goalgrid.domain.exception;

public class DuplicateEntityException extends GoalGridException {
    public DuplicateEntityException(String message) {
        super(message);
    }

    public DuplicateEntityException(String message, Throwable cause) {
        super(message, cause);
    }
}
