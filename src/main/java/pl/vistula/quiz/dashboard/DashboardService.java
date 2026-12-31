package pl.vistula.quiz.dashboard;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.vistula.quiz.dashboard.DashboardDtos.AttemptRow;
import pl.vistula.quiz.dashboard.DashboardDtos.LeaderboardRow;
import pl.vistula.quiz.dashboard.DashboardDtos.OptionCounts;
import pl.vistula.quiz.dashboard.DashboardDtos.QuestionStats;
import pl.vistula.quiz.dashboard.DashboardDtos.QuizDashboard;
import pl.vistula.quiz.dashboard.DashboardDtos.QuizOverview;
import pl.vistula.quiz.play.Attempt;
import pl.vistula.quiz.quiz.NotFoundException;
import pl.vistula.quiz.quiz.Quiz;
import pl.vistula.quiz.quiz.QuizRepository;

import java.util.Comparator;
import java.util.List;

/** Teacher dashboard: turns the SQL rows from ResultsRepository into the JSON the page shows. */
@Service
public class DashboardService {

    static final int LEADERBOARD_SIZE = 5;

    private final QuizRepository quizzes;
    private final ResultsRepository results;

    public DashboardService(QuizRepository quizzes, ResultsRepository results) {
        this.quizzes = quizzes;
        this.results = results;
    }

    @Transactional(readOnly = true)
    public List<QuizOverview> overview() {
        return results.overview().stream()
                .map(r -> new QuizOverview(toLong(r[0]), text(r[1]), text(r[2]), toLong(r[3]), toDouble(r[4])))
                .toList();
    }

    @Transactional(readOnly = true)
    public QuizDashboard quizDashboard(Long quizId) {
        Quiz quiz = findQuiz(quizId);

        Object[] s = results.summary(quizId).get(0);
        long attempts = toLong(s[0]);

        List<QuestionStats> questions = results.questionStatistics(quizId).stream()
                .map(DashboardService::toQuestionStats)
                .toList();

        // The hardest question: the lowest share of correct answers among questions somebody answered
        QuestionStats hardest = questions.stream()
                .filter(q -> q.correctRate() != null)
                .min(Comparator.comparingDouble(QuestionStats::correctRate).thenComparingInt(QuestionStats::position))
                .orElse(null);

        List<Object[]> top = results.leaderboard(quizId, LEADERBOARD_SIZE);
        List<LeaderboardRow> leaderboard = new java.util.ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            Object[] r = top.get(i);
            leaderboard.add(new LeaderboardRow(i + 1, toLong(r[0]), text(r[1]), toInt(r[2]), toInt(r[3]),
                    toDouble(r[4])));
        }

        return new QuizDashboard(quiz.getId(), quiz.getTitle(), quiz.getAccessCode(),
                attempts, toLong(s[1]), toDouble(s[2]), toDouble(s[3]), toDouble(s[4]),
                hardest, questions, leaderboard, attemptRows(quizId));
    }

    /** All attempts of a quiz as CSV (opens in Excel), newest first. */
    @Transactional(readOnly = true)
    public String resultsCsv(Long quizId) {
        findQuiz(quizId);
        StringBuilder csv = new StringBuilder("attempt_id,student_name,score,total,percent,submitted_at\n");
        for (AttemptRow r : attemptRows(quizId)) {
            csv.append(r.attemptId()).append(',')
                    .append(csvField(r.studentName())).append(',')
                    .append(r.score()).append(',')
                    .append(r.total()).append(',')
                    .append(r.percent()).append(',')
                    .append(r.submittedAt()).append('\n');
        }
        return csv.toString();
    }

    private List<AttemptRow> attemptRows(Long quizId) {
        return results.findByQuiz_IdOrderBySubmittedAtDescIdDesc(quizId).stream()
                .map(DashboardService::toAttemptRow)
                .toList();
    }

    private static AttemptRow toAttemptRow(Attempt a) {
        return new AttemptRow(a.getId(), a.getStudentName(), a.getScore(), a.getTotal(), a.percent(), a.getSubmittedAt());
    }

    private static QuestionStats toQuestionStats(Object[] r) {
        long answers = toLong(r[4]);
        long correct = toLong(r[5]);
        Double rate = answers == 0 ? null : Math.round(correct * 1000.0 / answers) / 10.0;
        return new QuestionStats(toLong(r[0]), toInt(r[1]), text(r[2]), text(r[3]), answers, correct, rate,
                new OptionCounts(toLong(r[6]), toLong(r[7]), toLong(r[8]), toLong(r[9]), toLong(r[10])));
    }

    private Quiz findQuiz(Long id) {
        return quizzes.findById(id).orElseThrow(() -> new NotFoundException("Quiz " + id + " not found"));
    }

    /** Quotes a CSV value if needed: Smith, "Jo" -> "Smith, ""Jo""" */
    static String csvField(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"") || value.contains("\n");
        return needsQuotes ? "\"" + value.replace("\"", "\"\"") + "\"" : value;
    }

    // A one-letter column such as correct_option can come back as a Character, so text goes through toString()
    private static String text(Object o) {
        return o == null ? null : o.toString();
    }

    // SQL numbers come back as Long, Integer or BigDecimal depending on the database: convert them in one place
    private static long toLong(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

    private static int toInt(Object o) {
        return o == null ? 0 : ((Number) o).intValue();
    }

    private static Double toDouble(Object o) {
        return o == null ? null : ((Number) o).doubleValue();
    }
}
