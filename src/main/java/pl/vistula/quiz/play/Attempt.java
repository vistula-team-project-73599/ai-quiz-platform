package pl.vistula.quiz.play;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import pl.vistula.quiz.quiz.Question;
import pl.vistula.quiz.quiz.Quiz;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** One row of the ATTEMPT table: one student submitting one quiz. */
@Entity
@Table(name = "attempt")
public class Attempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id")
    private Quiz quiz;

    @Column(name = "student_name")
    private String studentName;

    private int score;

    private int total;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<AttemptAnswer> answers = new ArrayList<>();

    protected Attempt() {
    }

    public Attempt(Quiz quiz, String studentName) {
        this.quiz = quiz;
        this.studentName = studentName;
        this.submittedAt = Instant.now();
    }

    /**
     * Records the student's answer to one question and updates the score.
     * The score is always computed here, on the server, from the correct option stored in the database:
     * the browser never decides what is correct.
     *
     * @param chosenOption "A".."D", or null if the student left the question unanswered (counts as wrong)
     */
    public void addAnswer(Question question, String chosenOption) {
        boolean correct = chosenOption != null && chosenOption.equals(question.getCorrectOption());
        answers.add(new AttemptAnswer(this, question, chosenOption, correct));
        total++;
        if (correct) {
            score++;
        }
    }

    /** Percentage with one decimal, e.g. 2 of 3 -> 66.7 */
    public double percent() {
        return total == 0 ? 0 : Math.round(score * 1000.0 / total) / 10.0;
    }

    public Long getId() { return id; }
    public Quiz getQuiz() { return quiz; }
    public String getStudentName() { return studentName; }
    public int getScore() { return score; }
    public int getTotal() { return total; }
    public Instant getSubmittedAt() { return submittedAt; }
    public List<AttemptAnswer> getAnswers() { return answers; }
}
