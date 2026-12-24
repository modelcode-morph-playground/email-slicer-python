package io.github.avimax37.emailslicer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;

/** Expected output of the CLI and the checks shared by the unit and packaged-JAR tests. */
final class CliOutput {

    static final String EOL = System.lineSeparator();
    static final String PROMPT = "Please enter your Email Id:" + EOL;

    /** What a finished run produced. */
    record Result(int exitCode, byte[] stdout, String stderr) {
    }

    private CliOutput() {
    }

    /** Prompt followed by the two result lines. */
    static String split(String username, String domain) {
        return PROMPT
                + "Your username is:  " + username + EOL
                + "Your domain is:  " + domain + EOL;
    }

    static void assertResult(Result result, int exitCode, String stdout, String stderr) {
        assertArrayEquals(stdout.getBytes(StandardCharsets.UTF_8), result.stdout(),
                () -> "stdout was: " + new String(result.stdout(), StandardCharsets.UTF_8));
        assertEquals(stderr, result.stderr());
        assertEquals(exitCode, result.exitCode());
    }
}
