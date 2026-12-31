package pl.vistula.quiz.play;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import pl.vistula.quiz.quiz.Question;

/** One row of the ATTEMPT_ANSWER table: the student's answer to one question of an attempt. */
@Entity
@Table(name = "attempt_answer")
public class AttemptAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id")
    private Attempt attempt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id")
    private Question question;

    @Column(name = "chosen_option")
    private String chosenOption;          // "A".."D", or null = not answered

    @Column(name = "is_correct")
    private boolean correct;

    protected AttemptAnswer() {
    }

    AttemptAnswer(Attempt attempt, Question question, String chosenOption, boolean correct) {
        this.attempt = attempt;
        this.question = question;
        this.chosenOption = chosenOption;
        this.correct = correct;
    }

    public Long getId() { return id; }
    public Attempt getAttempt() { return attempt; }
    public Question getQuestion() { return question; }
    public String getChosenOption() { return chosenOption; }
    public boolean isCorrect() { return correct; }
}
