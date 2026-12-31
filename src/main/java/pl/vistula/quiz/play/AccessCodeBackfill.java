package pl.vistula.quiz.play;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** At startup, gives an access code to every quiz saved before access codes existed. */
@Component
class AccessCodeBackfill implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AccessCodeBackfill.class);

    private final PlayService playService;

    AccessCodeBackfill(PlayService playService) {
        this.playService = playService;
    }

    @Override
    public void run(ApplicationArguments args) {
        int assigned = playService.assignMissingAccessCodes();
        if (assigned > 0) {
            log.info("Assigned access codes to {} existing quiz(zes)", assigned);
        }
    }
}
