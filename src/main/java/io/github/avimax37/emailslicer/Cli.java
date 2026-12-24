package io.github.avimax37.emailslicer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Command-line entry point: prompts for an email address, reads one line and
 * prints its username and domain. Command-line arguments are ignored.
 */
public final class Cli {

    private static final int EXIT_OK = 0;
    private static final int EXIT_ERROR = 1;

    /**
     * The characters trimmed from both ends of the input, including non-breaking
     * spaces. Java's {@code strip()} and {@code trim()} use different sets, so
     * neither can be used here.
     */
    private static final String WHITESPACE =
            "\t\n\u000B\f\r"
                    + "\u001C\u001D\u001E\u001F "
                    + "\u0085\u00A0\u1680"
                    + "\u2000\u2001\u2002\u2003\u2004\u2005\u2006\u2007\u2008\u2009\u200A"
                    + "\u2028\u2029\u202F\u205F\u3000";

    private Cli() {
    }

    /**
     * Runs the tool on the system streams and exits with its status.
     *
     * @param args ignored
     */
    public static void main(String[] args) {
        System.exit(run(System.in, System.out, System.err));
    }

    /**
     * Runs one prompt-and-slice session. Output is always encoded as UTF-8,
     * whatever encoding {@code out} was created with.
     *
     * @param in  source of the input line, read as UTF-8
     * @param out destination for the prompt and result
     * @param err destination for error messages
     * @return the process exit code: 0 on success (including an address without
     *         {@code @}), 1 if there is no input, it is not valid UTF-8, it
     *         cannot be read, or the output cannot be written
     */
    static int run(InputStream in, PrintStream out, PrintStream err) {
        PrintStream console = new PrintStream(out, false, StandardCharsets.UTF_8);
        console.println("Please enter your Email Id:");
        console.flush();

        String line;
        try {
            Optional<byte[]> bytes = readFirstLine(in);
            if (bytes.isEmpty()) {
                return fail(err, "Error: no input (end of stream).");
            }
            line = decodeUtf8(bytes.get());
        } catch (CharacterCodingException e) {
            return fail(err, "Error: input is not valid UTF-8.");
        } catch (IOException e) {
            return fail(err, "Error: could not read input: " + e.getMessage());
        }

        Optional<Slicer.Address> address = Slicer.slice(trimWhitespace(line));
        if (address.isPresent()) {
            // The two spaces after the colon are part of the expected output.
            console.println("Your username is:  " + address.get().username());
            console.println("Your domain is:  " + address.get().domain());
        } else {
            console.println("Please enter a valid Email Id.");
        }
        // PrintStream swallows write failures; checkError() flushes and reports them.
        if (console.checkError()) {
            return fail(err, "Error: could not write output.");
        }
        return EXIT_OK;
    }

    /** Removes leading and trailing characters found in {@code WHITESPACE}. */
    static String trimWhitespace(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && isWhitespace(text.charAt(start))) {
            start++;
        }
        while (end > start && isWhitespace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    /** Every trimmed character is in the BMP, so testing single chars is enough. */
    static boolean isWhitespace(int codePoint) {
        return WHITESPACE.indexOf(codePoint) >= 0;
    }

    /**
     * Reads the bytes up to, but not including, the first {@code \n} or the end of
     * the stream. Nothing after that line is decoded.
     *
     * @return the line's bytes, or empty if the stream ended before any byte
     */
    private static Optional<byte[]> readFirstLine(InputStream in) throws IOException {
        int next = in.read();
        if (next < 0) {
            return Optional.empty();
        }
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        while (next >= 0 && next != '\n') {
            line.write(next);
            next = in.read();
        }
        return Optional.of(line.toByteArray());
    }

    private static String decodeUtf8(byte[] bytes) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
    }

    private static int fail(PrintStream err, String message) {
        err.println(message);
        err.flush();
        return EXIT_ERROR;
    }
}
