package pl.vistula.quiz.play;

/** Turned into a 409 response: the request is valid, but the current state doesn't allow it (e.g. a quiz with no questions). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
