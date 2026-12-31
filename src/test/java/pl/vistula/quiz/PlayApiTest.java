package pl.vistula.quiz;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import pl.vistula.quiz.play.PlayService;
import pl.vistula.quiz.quiz.AccessCodes;
import pl.vistula.quiz.quiz.Quiz;
import pl.vistula.quiz.quiz.QuizRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Students taking quizzes with an access code, through the whole stack (MockMvc -> service -> H2).
 * The fake AI provider makes every generated question's correct answer "A".
 */
@SpringBootTest(properties = {
        "app.ai.provider=fake",
        "spring.datasource.url=jdbc:h2:mem:playtest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class PlayApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    QuizRepository quizzes;

    @Autowired
    PlayService playService;

    /** Generates a quiz with the fake provider; returns {quizId, accessCode, questionIds...}. */
    private record Created(long id, String code, List<Integer> questionIds) {
    }

    private Created generate(int questions) throws Exception {
        String json = mvc.perform(post("/api/quizzes/generate").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"topic": "Java", "difficulty": "EASY", "questionCount": %d}
                                """.formatted(questions)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Created(((Number) JsonPath.read(json, "$.id")).longValue(),
                JsonPath.read(json, "$.accessCode"), JsonPath.read(json, "$.questions[*].id"));
    }

    private String submit(String code, String body, int expectedStatus) throws Exception {
        return mvc.perform(post("/api/play/" + code + "/attempts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void everyQuizGetsAReadableAccessCode() throws Exception {
        Created quiz = generate(2);
        assertThat(quiz.code()).hasSize(AccessCodes.LENGTH);
        for (char c : quiz.code().toCharArray()) {
            assertThat(AccessCodes.ALPHABET).contains(String.valueOf(c));   // never 0, O, 1 or I
        }
        mvc.perform(get("/api/quizzes/" + quiz.id())).andExpect(jsonPath("$.accessCode").value(quiz.code()));
    }

    @Test
    void studentViewHidesTheCorrectAnswers() throws Exception {
        Created quiz = generate(3);

        mvc.perform(get("/api/play/" + quiz.code()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Quiz: Java"))
                .andExpect(jsonPath("$.questions", hasSize(3)))
                .andExpect(jsonPath("$.questions[0].optionA").exists())
                .andExpect(jsonPath("$.questions[0]", not(hasKey("correctOption"))))
                .andExpect(jsonPath("$.questions[0]", not(hasKey("explanation"))));
    }

    @Test
    void codeWorksInAnyCaseWithSpaces() throws Exception {
        Created quiz = generate(1);
        mvc.perform(get("/api/play/{code}", " " + quiz.code().toLowerCase() + " ")).andExpect(status().isOk());
    }

    @Test
    void serverScoresTheAttemptAndShowsTheCorrectAnswers() throws Exception {
        Created quiz = generate(3);
        List<Integer> q = quiz.questionIds();

        // Q1 correct (A), Q2 wrong (C), Q3 skipped
        String json = submit(quiz.code(), """
                {"studentName": "  Anna  ", "answers": [
                  {"questionId": %d, "option": "A"},
                  {"questionId": %d, "option": "C"}
                ]}
                """.formatted(q.get(0), q.get(1)), 201);

        assertThat((Integer) JsonPath.read(json, "$.score")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(json, "$.total")).isEqualTo(3);
        assertThat((Double) JsonPath.read(json, "$.percent")).isEqualTo(33.3);
        assertThat((String) JsonPath.read(json, "$.studentName")).isEqualTo("Anna");
        assertThat((Boolean) JsonPath.read(json, "$.answers[0].correct")).isTrue();
        assertThat((String) JsonPath.read(json, "$.answers[1].chosenOption")).isEqualTo("C");
        assertThat((String) JsonPath.read(json, "$.answers[1].correctOption")).isEqualTo("A");
        assertThat((Object) JsonPath.read(json, "$.answers[2].chosenOption")).isNull();
        assertThat((Boolean) JsonPath.read(json, "$.answers[2].correct")).isFalse();
        assertThat((String) JsonPath.read(json, "$.answers[0].explanation")).isNotBlank();

        // The result can be opened again later
        int attemptId = JsonPath.read(json, "$.attemptId");
        mvc.perform(get("/api/attempts/" + attemptId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(1))
                .andExpect(jsonPath("$.answers", hasSize(3)));
    }

    @Test
    void allCorrectGivesFullMarksAndALocationHeader() throws Exception {
        Created quiz = generate(2);
        mvc.perform(post("/api/play/" + quiz.code() + "/attempts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentName": "Ben", "answers": [
                                  {"questionId": %d, "option": "A"}, {"questionId": %d, "option": "A"}]}
                                """.formatted(quiz.questionIds().get(0), quiz.questionIds().get(1))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.score").value(2))
                .andExpect(jsonPath("$.percent").value(100.0));
    }

    @Test
    void invalidAttemptsAreRejected() throws Exception {
        Created quiz = generate(2);
        Created other = generate(1);
        int q1 = quiz.questionIds().get(0);

        // No name, invalid option letter -> 400 with field errors
        mvc.perform(post("/api/play/" + quiz.code() + "/attempts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentName": " ", "answers": [{"questionId": %d, "option": "E"}]}
                                """.formatted(q1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors", hasKey("studentName")))
                .andExpect(jsonPath("$.fieldErrors", hasKey("answers[0].option")));

        // A question from another quiz -> 400
        String wrongQuiz = submit(quiz.code(), """
                {"studentName": "Eve", "answers": [{"questionId": %d, "option": "A"}]}
                """.formatted(other.questionIds().get(0)), 400);
        assertThat((String) JsonPath.read(wrongQuiz, "$.message")).contains("not part of this quiz");

        // The same question twice -> 400
        String twice = submit(quiz.code(), """
                {"studentName": "Eve", "answers": [
                  {"questionId": %d, "option": "A"}, {"questionId": %d, "option": "B"}]}
                """.formatted(q1, q1), 400);
        assertThat((String) JsonPath.read(twice, "$.message")).contains("more than once");

        // No answers list at all -> 400
        submit(quiz.code(), "{\"studentName\": \"Eve\"}", 400);
    }

    @Test
    void unknownCodeAndUnknownAttemptGive404() throws Exception {
        mvc.perform(get("/api/play/NOPE99")).andExpect(status().isNotFound());
        submit("NOPE99", "{\"studentName\": \"X\", \"answers\": []}", 404);
        mvc.perform(get("/api/attempts/999999")).andExpect(status().isNotFound());
    }

    @Test
    void quizWithoutQuestionsCannotBeTaken() throws Exception {
        String json = mvc.perform(post("/api/quizzes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"Empty\", \"topic\": \"None\", \"difficulty\": \"EASY\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(json, "$.accessCode");

        mvc.perform(get("/api/play/" + code))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This quiz has no questions yet"));
    }

    @Test
    void teacherCanReplaceTheCodeAndTheOldOneStopsWorking() throws Exception {
        Created quiz = generate(1);

        String json = mvc.perform(post("/api/quizzes/" + quiz.id() + "/access-code"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newCode = JsonPath.read(json, "$.accessCode");

        assertThat(newCode).isNotEqualTo(quiz.code());
        mvc.perform(get("/api/play/" + quiz.code())).andExpect(status().isNotFound());
        mvc.perform(get("/api/play/" + newCode)).andExpect(status().isOk());
    }

    @Test
    void deletingAQuizDeletesItsAttempts() throws Exception {
        Created quiz = generate(1);
        String json = submit(quiz.code(), """
                {"studentName": "Tom", "answers": [{"questionId": %d, "option": "A"}]}
                """.formatted(quiz.questionIds().get(0)), 201);
        int attemptId = JsonPath.read(json, "$.attemptId");

        mvc.perform(delete("/api/quizzes/" + quiz.id())).andExpect(status().isNoContent());
        mvc.perform(get("/api/attempts/" + attemptId)).andExpect(status().isNotFound());
    }

    @Test
    void quizzesSavedBeforeAccessCodesGetOneAtStartup() throws Exception {
        Created created = generate(1);
        Quiz quiz = quizzes.findById(created.id()).orElseThrow();
        quiz.setAccessCode(null);            // like a quiz saved by the A15 version
        quizzes.saveAndFlush(quiz);

        assertThat(playService.assignMissingAccessCodes()).isGreaterThanOrEqualTo(1);
        assertThat(quizzes.findById(created.id()).orElseThrow().getAccessCode()).hasSize(AccessCodes.LENGTH);
    }
}
