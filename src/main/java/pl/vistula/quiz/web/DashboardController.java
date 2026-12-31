package pl.vistula.quiz.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import pl.vistula.quiz.dashboard.DashboardDtos.QuizDashboard;
import pl.vistula.quiz.dashboard.DashboardDtos.QuizOverview;
import pl.vistula.quiz.dashboard.DashboardService;

import java.util.List;

/**
 * Teacher dashboard:
 * GET /api/dashboard                       every quiz with its number of attempts and average score
 * GET /api/quizzes/{id}/dashboard          one quiz: summary, per-question statistics, leaderboard, attempts
 * GET /api/quizzes/{id}/results.csv        the attempts as a CSV file
 */
@RestController
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/api/dashboard")
    public List<QuizOverview> overview() {
        return service.overview();
    }

    @GetMapping("/api/quizzes/{id}/dashboard")
    public QuizDashboard quizDashboard(@PathVariable Long id) {
        return service.quizDashboard(id);
    }

    @GetMapping(value = "/api/quizzes/{id}/results.csv")
    public ResponseEntity<String> resultsCsv(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quiz-" + id + "-results.csv\"")
                .body(service.resultsCsv(id));
    }
}
