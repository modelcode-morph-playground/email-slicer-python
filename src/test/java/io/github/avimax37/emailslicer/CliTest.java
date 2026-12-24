package io.github.avimax37.emailslicer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Expected output is the reference behaviour of the tool, byte for byte. Input
 * that is not valid UTF-8 is rejected whatever the locale.
 */
class CliTest {

    private static final String EOL = System.lineSeparator();
    private static final String PROMPT = "Please enter your Email Id:" + EOL;
    private static final String INVALID_EMAIL = "Please enter a valid Email Id." + EOL;

    private static final String NO_INPUT_ERROR = "Error: no input (end of stream).";
    private static final String UTF8_ERROR = "Error: input is not valid UTF-8.";

    /** Every trimmed character except the line feed, once each, as UTF-8. */
    private static final String REFERENCE_PADDING_HEX =
            "090b0c0d1c1d1e1f20c285c2a0e19a80e28080e28081e28082e28083e28084e28085"
                    + "e28086e28087e28088e28089e2808ae280a8e280a9e280afe2819fe38080";

    static Stream<Arguments> addresses() {
        return Stream.of(
                arguments("normal", utf8("avimax37@gmail.com\n"), "avimax37", "gmail.com"),
                arguments("padded, several @", utf8("  a@b@c  \n"), "a", "b@c"),
                arguments("only @", utf8("@\n"), "", ""),
                arguments("@ at start", utf8("@gmail.com\n"), "", "gmail.com"),
                arguments("@ at end", utf8("avimax37@\n"), "avimax37", ""),
                arguments("no trailing newline", utf8("a@b"), "a", "b"),
                arguments("non-breaking spaces", utf8("\u00A0a@b\u00A0\n"), "a", "b"),
                arguments("lone CR inside", utf8("a@b\rc\n"), "a", "b\rc"),
                arguments("lone CR at end of stream", utf8("a@b\r"), "a", "b"),
                arguments("leading CR", utf8("\ra@b\n"), "a", "b"),
                arguments("CRLF", utf8("a@b\r\n"), "a", "b"),
                arguments("non-ASCII", utf8("josé@exämple.com\n"),
                        "josé", "exämple.com"),
                arguments("supplementary characters", utf8("😀@😀.com\n"),
                        "😀", "😀.com"),
                arguments("byte order mark kept", utf8("\uFEFFa@b\n"), "\uFEFFa", "b"),
                arguments("zero width spaces kept", utf8("\u200Ba@b\u200B\n"),
                        "\u200Ba", "b\u200B"),
                arguments("inner whitespace kept", utf8(" a @ b \n"), "a ", " b"),
                arguments("only the first line", utf8("a@b\nc@d\n"), "a", "b"),
                arguments("invalid UTF-8 on the second line", hex("6140620aff0a"), "a", "b"),
                arguments("truncated UTF-8 on the second line", hex("6140620ac3"), "a", "b"),
                arguments("all trimmed whitespace",
                        hex(REFERENCE_PADDING_HEX + "614062" + REFERENCE_PADDING_HEX + "0a"),
                        "a", "b"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("addresses")
    void printsUsernameAndDomain(String name, byte[] input, String username, String domain) {
        assertSplit(input, username, domain);
    }

    static Stream<Arguments> invalidAddresses() {
        return Stream.of(
                arguments("no @", utf8("abc\n")),
                arguments("no @, no trailing newline", utf8("abc")),
                arguments("empty line", utf8("\n")),
                arguments("whitespace only", utf8("   \n")),
                arguments("CR only", utf8("\r\n")),
                arguments("whitespace only at end of stream", utf8(" ")),
                arguments("empty first line before an address", utf8("\na@b\n")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidAddresses")
    void asksForValidAddress(String name, byte[] input) {
        Result result = run(new ByteArrayInputStream(input));

        assertResult(result, 0, PROMPT + INVALID_EMAIL, "");
    }

    @Test
    void failsWhenThereIsNoInput() {
        Result result = run(InputStream.nullInputStream());

        assertResult(result, 1, PROMPT, NO_INPUT_ERROR + EOL);
    }

    static Stream<Arguments> invalidUtf8() {
        return Stream.of(
                arguments("invalid byte in the first line", hex("61ff40620a")),
                arguments("truncated sequence at end of stream", hex("614062c3")),
                arguments("truncated sequence before newline", hex("614062c30a")),
                arguments("lone continuation byte", hex("8040620a")),
                arguments("overlong encoding", hex("c0af40620a")),
                arguments("encoded surrogate", hex("eda08040620a")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidUtf8")
    void rejectsInvalidUtf8(String name, byte[] input) {
        Result result = run(new ByteArrayInputStream(input));

        assertResult(result, 1, PROMPT, UTF8_ERROR + EOL);
    }

    @ParameterizedTest(name = "U+{0}")
    @ValueSource(ints = {
        0x0009, 0x000A, 0x000B, 0x000C, 0x000D, 0x001C, 0x001D, 0x001E, 0x001F, 0x0020,
        0x0085, 0x00A0, 0x1680, 0x2000, 0x2001, 0x2002, 0x2003, 0x2004, 0x2005, 0x2006,
        0x2007, 0x2008, 0x2009, 0x200A, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000})
    void trimsEveryWhitespaceCharacter(int codePoint) {
        String space = Character.toString(codePoint);

        assertEquals("a@b", Cli.trimWhitespace(space + space + "a@b" + space + space));
        assertEquals("", Cli.trimWhitespace(space));
        // A line feed ends the input line, so it cannot lead an address through run().
        if (codePoint != '\n') {
            assertSplit(utf8(space + "a@b" + space + "\n"), "a", "b");
        }
    }

    @ParameterizedTest(name = "U+{0}")
    @ValueSource(ints = {
        0x0000, 0x0008, 0x000E, 0x001B, 0x0021, 0x0084, 0x0086, 0x009F, 0x00A1, 0x167F,
        0x1681, 0x180E, 0x1FFF, 0x200B, 0x2027, 0x202A, 0x202E, 0x2030, 0x205E, 0x2060,
        0x2FFF, 0x3001, 0xFEFF})
    void keepsOtherCharacters(int codePoint) {
        String other = Character.toString(codePoint);

        assertEquals(other + "a@b" + other, Cli.trimWhitespace(other + "a@b" + other));
        assertSplit(utf8(other + "a@b" + other + "\n"), other + "a", "b" + other);
    }

    @Test
    void whitespaceSetIsExact() {
        int[] expected = Stream.of(
                        IntStream.rangeClosed(0x0009, 0x000D),
                        IntStream.rangeClosed(0x001C, 0x0020),
                        IntStream.of(0x0085, 0x00A0, 0x1680),
                        IntStream.rangeClosed(0x2000, 0x200A),
                        IntStream.of(0x2028, 0x2029, 0x202F, 0x205F, 0x3000))
                .flatMapToInt(range -> range)
                .toArray();

        int[] actual = IntStream.rangeClosed(0, Character.MAX_CODE_POINT)
                .filter(Cli::isWhitespace)
                .toArray();

        assertArrayEquals(expected, actual);
    }

    @Test
    void flushesPromptBeforeReadingInput() {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        String[] visibleAtFirstRead = new String[1];
        InputStream in = new InputStream() {
            private final InputStream line = new ByteArrayInputStream(utf8("a@b\n"));

            @Override
            public int read() throws IOException {
                if (visibleAtFirstRead[0] == null) {
                    visibleAtFirstRead[0] = stdout.toString(StandardCharsets.UTF_8);
                }
                return line.read();
            }
        };

        Cli.run(in, buffered(stdout), buffered(new ByteArrayOutputStream()));

        assertEquals(PROMPT, visibleAtFirstRead[0]);
    }

    @Test
    void reportsFailureToReadInput() {
        Result result = run(failingAfter(""));

        assertResult(result, 1, PROMPT, "Error: could not read input: stream broke" + EOL);
    }

    @Test
    void reportsFailureInTheMiddleOfTheLine() {
        Result result = run(failingAfter("a@b"));

        assertResult(result, 1, PROMPT, "Error: could not read input: stream broke" + EOL);
    }

    @Test
    void reportsFailureToWriteOutput() {
        PrintStream brokenStdout = new PrintStream(new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("disk full");
            }
        }, false, StandardCharsets.US_ASCII);
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();

        int exitCode = Cli.run(new ByteArrayInputStream(utf8("a@b\n")), brokenStdout,
                buffered(stderr));

        assertEquals(1, exitCode);
        assertEquals("Error: could not write output." + EOL,
                stderr.toString(StandardCharsets.UTF_8));
    }

    private static InputStream failingAfter(String text) {
        return new InputStream() {
            private final InputStream start = new ByteArrayInputStream(utf8(text));

            @Override
            public int read() throws IOException {
                int next = start.read();
                if (next < 0) {
                    throw new IOException("stream broke");
                }
                return next;
            }
        };
    }

    private record Result(int exitCode, byte[] stdout, String stderr) {
    }

    private static Result run(InputStream in) {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        int exitCode = Cli.run(in, buffered(stdout), buffered(stderr));
        return new Result(exitCode, stdout.toByteArray(), stderr.toString(StandardCharsets.UTF_8));
    }

    /**
     * A stream that holds output back until flushed and encodes text as ASCII, so
     * the assertions fail if run() forgets to flush or to choose UTF-8 itself.
     */
    private static PrintStream buffered(ByteArrayOutputStream sink) {
        return new PrintStream(new BufferedOutputStream(sink), false, StandardCharsets.US_ASCII);
    }

    private static void assertSplit(byte[] input, String username, String domain) {
        Result result = run(new ByteArrayInputStream(input));

        String expected = PROMPT
                + "Your username is:  " + username + EOL
                + "Your domain is:  " + domain + EOL;
        assertResult(result, 0, expected, "");
    }

    private static void assertResult(Result result, int exitCode, String stdout, String stderr) {
        assertArrayEquals(utf8(stdout), result.stdout(),
                () -> "stdout was: " + new String(result.stdout(), StandardCharsets.UTF_8));
        assertEquals(stderr, result.stderr());
        assertEquals(exitCode, result.exitCode());
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] hex(String digits) {
        return HexFormat.of().parseHex(digits);
    }
}
