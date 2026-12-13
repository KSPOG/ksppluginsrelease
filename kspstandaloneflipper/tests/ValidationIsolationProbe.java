package net.runelite.client.plugins.microbot.kspstandaloneflipper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.Appender;
import ch.qos.logback.core.ConsoleAppender;
import org.slf4j.LoggerFactory;

/** Verifies that validation runs cannot reuse the live client's logging environment. */
public final class ValidationIsolationProbe {
    private ValidationIsolationProbe() {}

    public static void main(String[] args) throws Exception {
        Path home = Path.of(System.getProperty("user.home")).toRealPath();
        Path temp = Path.of(System.getProperty("java.io.tmpdir")).toRealPath();
        Path config = Path.of(System.getProperty("logback.configurationFile", "")).toRealPath();

        require(home.equals(temp.resolve("home")), "Expected isolated validation home");
        require(temp.getFileName().toString().startsWith("suite-"), "Expected suite sandbox");
        require(config.equals(temp.resolve("logback-test.xml")), "Expected isolated logging configuration");
        require(Files.isRegularFile(config), "Logging configuration missing");
        require(!Files.exists(home.resolve(".runelite")), "Unexpected existing client directory");

        require(LoggerFactory.getILoggerFactory() instanceof LoggerContext,
                "Expected Logback logger context");
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        Iterator<Appender<ILoggingEvent>> appenders = context.getLoggerList().stream()
                .flatMap(logger -> {
                    Iterable<Appender<ILoggingEvent>> attached = logger::iteratorForAppenders;
                    return java.util.stream.StreamSupport.stream(attached.spliterator(), false);
                }).iterator();

        int consoleAppenders = 0;
        while (appenders.hasNext()) {
            Appender<ILoggingEvent> appender = appenders.next();
            require(appender instanceof ConsoleAppender, "Unexpected non-console appender");
            require(appender.isStarted(), "Inactive validation appender");
            consoleAppenders++;
        }
        require(consoleAppenders > 0, "No validation console appender configured");
        LoggerFactory.getLogger(ValidationIsolationProbe.class).info("Validation isolation probe");
        require(!Files.exists(home.resolve(".runelite")), "Logging created client directory");
        System.out.println("Isolated validation home, temporary directory and console logging passed");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
