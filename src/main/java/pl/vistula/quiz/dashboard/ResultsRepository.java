package pl.vistula.quiz.dashboard;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import pl.vistula.quiz.play.Attempt;

import java.util.List;

/**
 * Read-only queries for the teacher dashboard.
 * The statistics are hand-written SQL (JOIN, GROUP BY, aggregates, CASE, LIMIT) and return plain rows (Object[]),
 * which works the same on H2 (tests, local) and PostgreSQL (production).
 */
public interface ResultsRepository extends Repository<Attempt, Long> {

    /** Attempts of one quiz, newest first (Spring Data builds this query from the method name). */
    List<Attempt> findByQuiz_IdOrderBySubmittedAtDescIdDesc(Long quizId);

    /**
     * All quizzes with how often they were taken and the average score.
     * LEFT JOIN keeps quizzes nobody has taken yet (attempts = 0, average = null).
     * Row: [quiz id, title, access code, attempts, average percent]
     */
    @Query(nativeQuery = true, value = """
            select q.id,
                   q.title,
                   q.access_code,
                   count(a.id)                                   as attempts,
                   round(avg(100.0 * a.score / a.total), 1)      as average_percent
            from quiz q
            left join attempt a on a.quiz_id = q.id
            group by q.id, q.title, q.access_code
            order by count(a.id) desc, q.id desc
            """)
    List<Object[]> overview();

    /**
     * Summary of one quiz's attempts. Always exactly one row (aggregates without GROUP BY).
     * Row: [attempts, distinct students, average percent, best percent, worst percent]
     */
    @Query(nativeQuery = true, value = """
            select count(*)                                         as attempts,
                   count(distinct lower(a.student_name))           as students,
                   round(avg(100.0 * a.score / a.total), 1)         as average_percent,
                   round(max(100.0 * a.score / a.total), 1)         as best_percent,
                   round(min(100.0 * a.score / a.total), 1)         as worst_percent
            from attempt a
            where a.quiz_id = :quizId
            """)
    List<Object[]> summary(@Param("quizId") Long quizId);

    /**
     * For every question of a quiz: how many students answered it, how many were right,
     * and how many chose each option (to spot a misleading wrong option).
     * Row: [question id, position, text, correct option, answers, correct, A, B, C, D, skipped]
     */
    @Query(nativeQuery = true, value = """
            select qu.id,
                   qu.sort_order,
                   qu.question_text,
                   qu.correct_option,
                   count(aa.id)                                                    as answers,
                   count(case when aa.is_correct then 1 end)                       as correct_count,
                   count(case when aa.chosen_option = 'A' then 1 end)              as chose_a,
                   count(case when aa.chosen_option = 'B' then 1 end)              as chose_b,
                   count(case when aa.chosen_option = 'C' then 1 end)              as chose_c,
                   count(case when aa.chosen_option = 'D' then 1 end)              as chose_d,
                   count(case when aa.id is not null and aa.chosen_option is null then 1 end) as skipped
            from question qu
            left join attempt_answer aa on aa.question_id = qu.id
            where qu.quiz_id = :quizId
            group by qu.id, qu.sort_order, qu.question_text, qu.correct_option
            order by qu.sort_order
            """)
    List<Object[]> questionStatistics(@Param("quizId") Long quizId);

    /**
     * Best attempts of a quiz: highest percentage first; on a tie, whoever submitted first.
     * Row: [attempt id, student name, score, total, percent]
     */
    @Query(nativeQuery = true, value = """
            select a.id,
                   a.student_name,
                   a.score,
                   a.total,
                   round(100.0 * a.score / a.total, 1) as percent
            from attempt a
            where a.quiz_id = :quizId
            order by 100.0 * a.score / a.total desc, a.submitted_at asc, a.id asc
            limit :limit
            """)
    List<Object[]> leaderboard(@Param("quizId") Long quizId, @Param("limit") int limit);
}
