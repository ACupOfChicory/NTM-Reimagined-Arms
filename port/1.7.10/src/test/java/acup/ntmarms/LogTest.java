package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/** Core's log lines reach the game's log4j: slf4j finds the port's provider, not its silent own. */
class LogTest {
    @Test
    void slf4jGoesToLog4j() {
        assertEquals("acup.ntmarms.log.Log4jLogger", LoggerFactory.getLogger("ntmarms").getClass().getName());
    }
}
