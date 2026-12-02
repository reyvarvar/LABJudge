package labjudge.exception;

public final class InvalidRubricException extends IllegalArgumentException {
    public InvalidRubricException() { super("Rubric weights must be nonnegative and sum to 100."); }
}
