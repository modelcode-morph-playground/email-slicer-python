package io.github.avimax37.emailslicer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * Runs the packaged JAR with {@code java -jar} to check the manifest, the wiring
 * of the system streams and the exit codes.
 */
class CliIT {

    private static final String EOL = System.lineSeparator();
    private static final String PROMPT = "Please enter your Email Id:" + EOL;

    @Test
    void printsUsernameAndDomain() throws Exception {
        Result result = launch("avimax37@gmail.com\n");

        assertResult(result, 0, PROMPT
                + "Your username is:  avimax37" + EOL
                + "Your domain is:  gmail.com" + EOL, "");
    }

    @Test
    void asksForValidAddress() throws Exception {
        Result result = launch("abc\n");

        assertResult(result, 0, PROMPT + "Please enter a valid Email Id." + EOL, "");
    }

    @Test
    void failsAtEndOfStream() throws Exception {
        Result result = launch("");

        assertResult(result, 1, PROMPT, "Error: no input (end of stream)." + EOL);
    }

    @Test
    void readsAndWritesUtf8UnderTheCLocale() throws Exception {
        Result result = launch("josé@exämple.com\n");

        assertResult(result, 0, PROMPT
                + "Your username is:  josé" + EOL
                + "Your domain is:  exämple.com" + EOL, "");
    }

    @Test
    void ignoresCommandLineArguments() throws Exception {
        Result result = launch("a@b\n", "--help", "other@example.com");

        assertResult(result, 0, PROMPT
                + "Your username is:  a" + EOL
                + "Your domain is:  b" + EOL, "");
    }

    private record Result(int exitCode, byte[] stdout, String stderr) {
    }

    private static Result launch(String input, String... args)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar",
                Path.of("target", "email-slicer.jar").toString()));
        command.addAll(List.of(args));
        ProcessBuilder builder = new ProcessBuilder(command);
        Map<String, String> environment = builder.environment();
        // The JVM announces these on stderr, which would break the assertions.
        environment.remove("JAVA_TOOL_OPTIONS");
        environment.remove("_JAVA_OPTIONS");
        environment.remove("JDK_JAVA_OPTIONS");
        // A non-UTF-8 locale, so relying on the platform charset would show.
        environment.put("LC_ALL", "C");

        Process process = builder.start();
        try {
            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(input.getBytes(StandardCharsets.UTF_8));
            }
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), "the JAR did not exit");
            // The output is far smaller than a pipe buffer, so reading after exit is safe.
            return new Result(
                    process.exitValue(),
                    process.getInputStream().readAllBytes(),
                    new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8));
        } finally {
            process.destroyForcibly();
        }
    }

    private static void assertResult(Result result, int exitCode, String stdout, String stderr) {
        assertEquals(stderr, result.stderr());
        assertArrayEquals(stdout.getBytes(StandardCharsets.UTF_8), result.stdout(),
                () -> "stdout was: " + new String(result.stdout(), StandardCharsets.UTF_8));
        assertEquals(exitCode, result.exitCode());
    }
}
