package pl.vistula.quiz.play;

/** Turned into a 400 response: the request is well-formed JSON but breaks a rule (e.g. a question from another quiz). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
