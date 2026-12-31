package pl.vistula.quiz.play;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import pl.vistula.quiz.quiz.Difficulty;

import java.time.Instant;
import java.util.List;

/** JSON shapes of the student side of the API (taking a quiz and seeing the result). */
public final class PlayDtos {

    private PlayDtos() {
    }

    // ---------- what the student sees BEFORE answering: no correct answers, no explanations ----------

    public record PlayQuestion(Long id, int position, String text,
                               String optionA, String optionB, String optionC, String optionD) {
    }

    public record PlayQuiz(Long quizId, String accessCode, String title, String topic, Difficulty difficulty,
                           List<PlayQuestion> questions) {
    }

    // ---------- what the student sends ----------

    /** option is null when the student skipped the question. */
    public record AnswerRequest(
            @NotNull(message = "questionId is required") Long questionId,
            @Pattern(regexp = "[ABCD]", message = "option must be A, B, C or D") String option) {
    }

    public record AttemptRequest(
            @NotBlank(message = "Your name is required")
            @Size(max = 100, message = "Name can have at most 100 characters")
            String studentName,

            @NotNull(message = "answers is required")
            @Size(max = 100, message = "Too many answers")
            List<@Valid AnswerRequest> answers) {
    }

    // ---------- what the student sees AFTER submitting ----------

    public record AnswerResult(Long questionId, int position, String text, String chosenOption,
                               String correctOption, boolean correct, String explanation) {
    }

    public record AttemptResult(Long attemptId, Long quizId, String quizTitle, String accessCode, String studentName,
                                int score, int total, double percent, Instant submittedAt,
                                List<AnswerResult> answers) {
    }

    public record AccessCodeResponse(Long quizId, String accessCode) {
    }
}
