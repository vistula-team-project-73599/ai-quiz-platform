package pl.vistula.quiz.dashboard;

import java.time.Instant;
import java.util.List;

/** JSON shapes of the teacher dashboard. */
public final class DashboardDtos {

    private DashboardDtos() {
    }

    /** One line of the overview: a quiz and how it was taken. averagePercent is null if nobody took it. */
    public record QuizOverview(Long quizId, String title, String accessCode, long attempts, Double averagePercent) {
    }

    public record OptionCounts(long a, long b, long c, long d, long skipped) {
    }

    /** correctRate is a percentage (null if nobody answered the question yet). */
    public record QuestionStats(Long questionId, int position, String text, String correctOption,
                                long answers, long correct, Double correctRate, OptionCounts chosen) {
    }

    public record AttemptRow(Long attemptId, String studentName, int score, int total, double percent,
                             Instant submittedAt) {
    }

    public record LeaderboardRow(int rank, Long attemptId, String studentName, int score, int total, double percent) {
    }

    /** Everything the dashboard page shows for one quiz. Percentages are null while there are no attempts. */
    public record QuizDashboard(Long quizId, String title, String accessCode,
                                long attempts, long students,
                                Double averagePercent, Double bestPercent, Double worstPercent,
                                QuestionStats hardestQuestion,
                                List<QuestionStats> questions,
                                List<LeaderboardRow> leaderboard,
                                List<AttemptRow> recentAttempts) {
    }
}
