package bg.tues.goalgrid.domain.exception;

public class EntityInUseException extends GoalGridException {
    public EntityInUseException(String message) {
        super(message);
    }

    public EntityInUseException(String message, Throwable cause) {
        super(message, cause);
    }
}
