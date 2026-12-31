package pl.vistula.quiz.web;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pl.vistula.quiz.play.PlayDtos.AccessCodeResponse;
import pl.vistula.quiz.play.PlayDtos.AttemptRequest;
import pl.vistula.quiz.play.PlayDtos.AttemptResult;
import pl.vistula.quiz.play.PlayDtos.PlayQuiz;
import pl.vistula.quiz.play.PlayService;

import java.net.URI;

/**
 * Students:
 * GET  /api/play/{code}              the quiz without correct answers (404 unknown code, 409 no questions)
 * POST /api/play/{code}/attempts     submit answers -> 201 with the score and the correct answers
 * GET  /api/attempts/{id}            an attempt's result again (e.g. after a page refresh)
 * Teacher:
 * POST /api/quizzes/{id}/access-code replace the quiz's access code
 */
@RestController
public class PlayController {

    private final PlayService service;

    public PlayController(PlayService service) {
        this.service = service;
    }

    @GetMapping("/api/play/{code}")
    public PlayQuiz open(@PathVariable String code) {
        return service.open(code);
    }

    @PostMapping("/api/play/{code}/attempts")
    public ResponseEntity<AttemptResult> submit(@PathVariable String code, @Valid @RequestBody AttemptRequest request) {
        AttemptResult result = service.submit(code, request);
        return ResponseEntity.created(URI.create("/api/attempts/" + result.attemptId())).body(result);
    }

    @GetMapping("/api/attempts/{id}")
    public AttemptResult attempt(@PathVariable Long id) {
        return service.getAttempt(id);
    }

    @PostMapping("/api/quizzes/{id}/access-code")
    public AccessCodeResponse newAccessCode(@PathVariable Long id) {
        return service.newAccessCode(id);
    }
}
