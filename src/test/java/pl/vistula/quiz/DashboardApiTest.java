package pl.vistula.quiz;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The teacher dashboard and its SQL statistics, through the whole stack (MockMvc -> service -> native SQL on H2).
 * The fake AI provider makes every correct answer "A".
 */
@SpringBootTest(properties = {
        "app.ai.provider=fake",
        "spring.datasource.url=jdbc:h2:mem:dashboardtest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class DashboardApiTest {

    @Autowired
    MockMvc mvc;

    private record Created(long id, String code, List<Integer> questionIds) {
    }

    private Created generate(int questions) throws Exception {
        String json = mvc.perform(post("/api/quizzes/generate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\": \"SQL\", \"difficulty\": \"MEDIUM\", \"questionCount\": " + questions + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Created(((Number) JsonPath.read(json, "$.id")).longValue(),
                JsonPath.read(json, "$.accessCode"), JsonPath.read(json, "$.questions[*].id"));
    }

    /** Submits one attempt; options are given in question order, null = skipped. */
    private void attempt(Created quiz, String name, String... options) throws Exception {
        StringBuilder answers = new StringBuilder();
        for (int i = 0; i < options.length; i++) {
            if (i > 0) answers.append(',');
            String option = options[i] == null ? "null" : "\"" + options[i] + "\"";
            answers.append("{\"questionId\": ").append(quiz.questionIds().get(i)).append(", \"option\": ").append(option).append('}');
        }
        mvc.perform(post("/api/play/" + quiz.code() + "/attempts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentName\": \"" + name.replace("\"", "\\\"") + "\", \"answers\": [" + answers + "]}"))
                .andExpect(status().isCreated());
    }

    @Test
    void quizDashboardSummarisesTheAttemptsWithSql() throws Exception {
        Created quiz = generate(2);
        attempt(quiz, "Anna", "A", "A");      // 2/2 = 100 %
        attempt(quiz, "Ben", "A", "C");       // 1/2 = 50 %
        attempt(quiz, "Cleo", "B", null);     // 0/2 = 0 %, question 2 skipped
        attempt(quiz, "anna", "A", "B");      // 1/2 = 50 %, same student as "Anna"

        mvc.perform(get("/api/quizzes/" + quiz.id() + "/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessCode").value(quiz.code()))
                .andExpect(jsonPath("$.attempts").value(4))
                .andExpect(jsonPath("$.students").value(3))
                .andExpect(jsonPath("$.averagePercent").value(50.0))
                .andExpect(jsonPath("$.bestPercent").value(100.0))
                .andExpect(jsonPath("$.worstPercent").value(0.0))

                // Question 1: 3 of 4 correct; one student chose B
                .andExpect(jsonPath("$.questions[0].answers").value(4))
                .andExpect(jsonPath("$.questions[0].correct").value(3))
                .andExpect(jsonPath("$.questions[0].correctRate").value(75.0))
                .andExpect(jsonPath("$.questions[0].chosen.a").value(3))
                .andExpect(jsonPath("$.questions[0].chosen.b").value(1))

                // Question 2: 1 of 4 correct (A), one each chose C and B, one skipped -> the hardest question
                .andExpect(jsonPath("$.questions[1].correctRate").value(25.0))
                .andExpect(jsonPath("$.questions[1].chosen.c").value(1))
                .andExpect(jsonPath("$.questions[1].chosen.skipped").value(1))
                .andExpect(jsonPath("$.hardestQuestion.position").value(2))

                // Leaderboard: best first; Ben and the second "anna" both have 50 %, Ben submitted first
                .andExpect(jsonPath("$.leaderboard", hasSize(4)))
                .andExpect(jsonPath("$.leaderboard[0].studentName").value("Anna"))
                .andExpect(jsonPath("$.leaderboard[0].rank").value(1))
                .andExpect(jsonPath("$.leaderboard[1].studentName").value("Ben"))
                .andExpect(jsonPath("$.leaderboard[3].studentName").value("Cleo"))

                // Attempts: newest first
                .andExpect(jsonPath("$.recentAttempts", hasSize(4)))
                .andExpect(jsonPath("$.recentAttempts[0].studentName").value("anna"));
    }

    @Test
    void leaderboardShowsAtMostFiveAttempts() throws Exception {
        Created quiz = generate(1);
        for (int i = 1; i <= 7; i++) {
            attempt(quiz, "Student " + i, i % 2 == 0 ? "A" : "B");
        }
        mvc.perform(get("/api/quizzes/" + quiz.id() + "/dashboard"))
                .andExpect(jsonPath("$.attempts").value(7))
                .andExpect(jsonPath("$.leaderboard", hasSize(5)))
                .andExpect(jsonPath("$.leaderboard[0].percent").value(100.0))
                .andExpect(jsonPath("$.recentAttempts", hasSize(7)));
    }

    @Test
    void quizNobodyTookShowsZerosAndNoHardestQuestion() throws Exception {
        Created quiz = generate(2);
        mvc.perform(get("/api/quizzes/" + quiz.id() + "/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attempts").value(0))
                .andExpect(jsonPath("$.averagePercent").value(nullValue()))
                .andExpect(jsonPath("$.hardestQuestion").value(nullValue()))
                .andExpect(jsonPath("$.questions", hasSize(2)))
                .andExpect(jsonPath("$.questions[0].correctRate").value(nullValue()))
                .andExpect(jsonPath("$.leaderboard", hasSize(0)));
    }

    @Test
    void overviewListsEveryQuizIncludingOnesNobodyTook() throws Exception {
        Created taken = generate(1);
        Created untaken = generate(1);
        attempt(taken, "Dan", "A");
        attempt(taken, "Eva", "B");

        String json = mvc.perform(get("/api/dashboard"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<Integer> takenAttempts = JsonPath.read(json, "$[?(@.quizId == " + taken.id() + ")].attempts");
        List<Double> takenAverage = JsonPath.read(json, "$[?(@.quizId == " + taken.id() + ")].averagePercent");
        List<Integer> untakenAttempts = JsonPath.read(json, "$[?(@.quizId == " + untaken.id() + ")].attempts");
        assertThat(takenAttempts).containsExactly(2);
        assertThat(takenAverage).containsExactly(50.0);
        assertThat(untakenAttempts).containsExactly(0);
    }

    @Test
    void resultsCanBeDownloadedAsCsv() throws Exception {
        Created quiz = generate(1);
        attempt(quiz, "Smith, \"Jo\"", "A");

        String csv = mvc.perform(get("/api/quizzes/" + quiz.id() + "/results.csv"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"quiz-" + quiz.id() + "-results.csv\""))
                .andReturn().getResponse().getContentAsString();

        String[] lines = csv.split("\n");
        assertThat(lines[0]).isEqualTo("attempt_id,student_name,score,total,percent,submitted_at");
        assertThat(lines[1]).contains(",\"Smith, \"\"Jo\"\"\",1,1,100.0,");   // comma and quotes escaped
    }

    @Test
    void unknownQuizGives404() throws Exception {
        mvc.perform(get("/api/quizzes/999999/dashboard")).andExpect(status().isNotFound());
        mvc.perform(get("/api/quizzes/999999/results.csv")).andExpect(status().isNotFound());
    }
}
