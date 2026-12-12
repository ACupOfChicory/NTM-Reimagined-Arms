package acup.gunfeel.log;

import org.apache.logging.log4j.LogManager;
import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.LegacyAbstractLogger;
import org.slf4j.helpers.MessageFormatter;

/** An slf4j logger over log4j 2.0-beta9's of the same name: the message is put together by slf4j's own rules. */
final class Log4jLogger extends LegacyAbstractLogger {
    private static final long serialVersionUID = 1L;
    private final transient org.apache.logging.log4j.Logger log;

    Log4jLogger(String name) {
        this.name = name;
        this.log = LogManager.getLogger(name);
    }

    @Override
    protected void handleNormalizedLoggingCall(Level level, Marker marker, String pattern, Object[] args, Throwable thrown) {
        String text = MessageFormatter.basicArrayFormat(pattern, args);
        switch (level) {
            case ERROR -> log.error(text, thrown);
            case WARN -> log.warn(text, thrown);
            case INFO -> log.info(text, thrown);
            case DEBUG -> log.debug(text, thrown);
            case TRACE -> log.trace(text, thrown);
        }
    }

    @Override
    protected String getFullyQualifiedCallerName() {
        return null;
    }

    @Override
    public boolean isTraceEnabled() {
        return log.isTraceEnabled();
    }

    @Override
    public boolean isDebugEnabled() {
        return log.isDebugEnabled();
    }

    @Override
    public boolean isInfoEnabled() {
        return log.isInfoEnabled();
    }

    @Override
    public boolean isWarnEnabled() {
        return log.isWarnEnabled();
    }

    @Override
    public boolean isErrorEnabled() {
        return log.isErrorEnabled();
    }
}
