package pl.vistula.quiz.play;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.vistula.quiz.play.PlayDtos.AccessCodeResponse;
import pl.vistula.quiz.play.PlayDtos.AnswerRequest;
import pl.vistula.quiz.play.PlayDtos.AnswerResult;
import pl.vistula.quiz.play.PlayDtos.AttemptRequest;
import pl.vistula.quiz.play.PlayDtos.AttemptResult;
import pl.vistula.quiz.play.PlayDtos.PlayQuestion;
import pl.vistula.quiz.play.PlayDtos.PlayQuiz;
import pl.vistula.quiz.quiz.AccessCodes;
import pl.vistula.quiz.quiz.NotFoundException;
import pl.vistula.quiz.quiz.Question;
import pl.vistula.quiz.quiz.Quiz;
import pl.vistula.quiz.quiz.QuizRepository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Students take a quiz: open it by access code -> answer -> the server scores and saves the attempt.
 */
@Service
public class PlayService {

    private final QuizRepository quizzes;
    private final AttemptRepository attempts;

    public PlayService(QuizRepository quizzes, AttemptRepository attempts) {
        this.quizzes = quizzes;
        this.attempts = attempts;
    }

    /** The quiz as a student sees it before answering: the correct answers are NOT included. */
    @Transactional(readOnly = true)
    public PlayQuiz open(String code) {
        Quiz quiz = playableQuiz(code);
        List<PlayQuestion> questions = quiz.getQuestions().stream()
                .map(q -> new PlayQuestion(q.getId(), q.getSortOrder(), q.getText(),
                        q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD()))
                .toList();
        return new PlayQuiz(quiz.getId(), quiz.getAccessCode(), quiz.getTitle(), quiz.getTopic(),
                quiz.getDifficulty(), questions);
    }

    @Transactional
    public AttemptResult submit(String code, AttemptRequest request) {
        Quiz quiz = playableQuiz(code);

        Map<Long, Question> questionsById = new HashMap<>();
        for (Question q : quiz.getQuestions()) {
            questionsById.put(q.getId(), q);
        }

        // Check the answers: each question at most once, and only questions of THIS quiz
        Map<Long, String> chosenByQuestion = new HashMap<>();
        for (AnswerRequest answer : request.answers()) {
            if (!questionsById.containsKey(answer.questionId())) {
                throw new BadRequestException("Question " + answer.questionId() + " is not part of this quiz");
            }
            if (chosenByQuestion.containsKey(answer.questionId())) {
                throw new BadRequestException("Question " + answer.questionId() + " was answered more than once");
            }
            chosenByQuestion.put(answer.questionId(), answer.option());
        }

        // Score every question of the quiz; questions without an answer count as wrong
        Attempt attempt = new Attempt(quiz, request.studentName().trim());
        for (Question q : quiz.getQuestions()) {
            attempt.addAnswer(q, chosenByQuestion.get(q.getId()));
        }
        return toResult(attempts.save(attempt));
    }

    @Transactional(readOnly = true)
    public AttemptResult getAttempt(Long id) {
        return toResult(attempts.findById(id)
                .orElseThrow(() -> new NotFoundException("Attempt " + id + " not found")));
    }

    /** The teacher replaces the code, e.g. after the test; the old code stops working immediately. */
    @Transactional
    public AccessCodeResponse newAccessCode(Long quizId) {
        Quiz quiz = quizzes.findById(quizId)
                .orElseThrow(() -> new NotFoundException("Quiz " + quizId + " not found"));
        quiz.setAccessCode(uniqueCode());
        return new AccessCodeResponse(quiz.getId(), quiz.getAccessCode());
    }

    /** Gives a code to quizzes created before access codes existed. Runs at startup. */
    @Transactional
    public int assignMissingAccessCodes() {
        List<Quiz> withoutCode = quizzes.findByAccessCodeIsNull();
        for (Quiz quiz : withoutCode) {
            quiz.setAccessCode(uniqueCode());
        }
        return withoutCode.size();
    }

    private Quiz playableQuiz(String code) {
        Quiz quiz = quizzes.findByAccessCode(AccessCodes.normalise(code))
                .orElseThrow(() -> new NotFoundException("No quiz has the access code '" + code + "'"));
        if (quiz.getQuestions().isEmpty()) {
            throw new ConflictException("This quiz has no questions yet");
        }
        return quiz;
    }

    private String uniqueCode() {
        for (int i = 0; i < 10; i++) {
            String code = AccessCodes.newCode();
            if (!quizzes.existsByAccessCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not find a free access code");
    }

    private static AttemptResult toResult(Attempt a) {
        List<AnswerResult> answers = a.getAnswers().stream()
                .map(ans -> {
                    Question q = ans.getQuestion();
                    return new AnswerResult(q.getId(), q.getSortOrder(), q.getText(), ans.getChosenOption(),
                            q.getCorrectOption(), ans.isCorrect(), q.getExplanation());
                })
                .toList();
        Quiz quiz = a.getQuiz();
        return new AttemptResult(a.getId(), quiz.getId(), quiz.getTitle(), quiz.getAccessCode(), a.getStudentName(),
                a.getScore(), a.getTotal(), a.percent(), a.getSubmittedAt(), answers);
    }
}
