"""Functional tests of the packaged command line: ``java -jar target/email-slicer.jar``.

Build the JAR first with ``./mvnw verify``; ``java`` must be on PATH. Expected values
come from the specification's behaviour table and Design Decisions 4 and 5.

Only the standard library is used, so pytest is the runner but not an import.
"""

import os
import select
import shutil
import subprocess
import time
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[3]
JAR = REPO_ROOT / "target" / "email-slicer.jar"
EOL = os.linesep.encode("ascii")
PROMPT = b"Please enter your Email Id:" + EOL
INVALID = PROMPT + b"Please enter a valid Email Id." + EOL
TIMEOUT = 30

# The characters Python's str.strip() removes (Design Decision 5).
PYTHON_WHITESPACE = [
    chr(code)
    for code in [
        *range(0x09, 0x0E),
        *range(0x1C, 0x21),
        0x85,
        0xA0,
        0x1680,
        *range(0x2000, 0x200B),
        0x2028,
        0x2029,
        0x202F,
        0x205F,
        0x3000,
    ]
]

# Every process run by these tests, so a runner can report what was observed.
INVOCATIONS = []


def sliced(username, domain):
    """The complete expected stdout for an address containing ``@``."""
    return (
        PROMPT
        + b"Your username is:  " + username.encode("utf-8") + EOL
        + b"Your domain is:  " + domain.encode("utf-8") + EOL
    )


def command(args=()):
    java = shutil.which("java")
    assert java, "java is not on PATH"
    assert JAR.is_file(), f"{JAR} is missing; run ./mvnw verify first"
    return [java, "-jar", str(JAR), *args]


def environment(locale=None):
    env = dict(os.environ)
    # The JVM announces these on stderr, which would break exact assertions.
    for name in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS"):
        env.pop(name, None)
    if locale is not None:
        env["LC_ALL"] = locale
    return env


def record(stdin, args, code, stdout, stderr):
    INVOCATIONS.append(
        {"stdin": stdin, "args": list(args), "code": code, "stdout": stdout, "stderr": stderr}
    )


def run_cli(stdin, args=(), locale=None):
    result = subprocess.run(
        command(args),
        input=stdin,
        capture_output=True,
        env=environment(locale),
        timeout=TIMEOUT,
    )
    record(stdin, args, result.returncode, result.stdout, result.stderr)
    return result.returncode, result.stdout, result.stderr


def assert_success(stdin, expected_stdout, **options):
    code, stdout, stderr = run_cli(stdin, **options)
    assert (code, stdout, stderr) == (0, expected_stdout, b""), (stdin, code, stdout, stderr)


def assert_failure_with_message(code, stdout, stderr):
    assert code == 1, (code, stdout, stderr)
    assert stdout == PROMPT, stdout
    lines = stderr.decode("utf-8").splitlines()
    assert len(lines) == 1 and lines[0].strip(), stderr
    assert "Exception" not in lines[0] and len(lines[0]) <= 120, stderr


# --- behaviour table ---------------------------------------------------------


def test_slices_normal_address():
    assert_success(b"avimax37@gmail.com\n", sliced("avimax37", "gmail.com"))


def test_trims_and_splits_at_first_at():
    assert_success(b"  a@b@c  \n", sliced("a", "b@c"))


def test_lone_at_gives_empty_parts():
    assert_success(b"@\n", sliced("", ""))


def test_at_on_either_end_gives_one_empty_part():
    assert_success(b"@example.com\n", sliced("", "example.com"))
    assert_success(b"user@\n", sliced("user", ""))


def test_address_without_at_is_invalid():
    assert_success(b"abc\n", INVALID)


def test_empty_or_blank_line_is_invalid():
    assert_success(b"\n", INVALID)
    assert_success(b" \t \r\n", INVALID)


def test_no_trailing_newline():
    assert_success(b"a@b", sliced("a", "b"))


def test_end_of_stream_fails():
    assert_failure_with_message(*run_cli(b""))


# --- line reading ------------------------------------------------------------


def test_only_first_line_is_used():
    assert_success(b"first@one.com\nsecond@two.com\n", sliced("first", "one.com"))
    assert_success(b"\nsecond@two.com\n", INVALID)


def test_crlf_line_ending_is_trimmed():
    assert_success(b"a@b.com\r\n", sliced("a", "b.com"))


def test_lone_carriage_return_is_kept():
    assert_success(b"a@b\rc\n", sliced("a", "b\rc"))


def test_exits_after_first_line_while_stdin_stays_open():
    process = subprocess.Popen(
        command(),
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        env=environment(),
    )
    try:
        process.stdin.write(b"a@b\n")
        process.stdin.flush()
        code = process.wait(timeout=TIMEOUT)  # stdin is deliberately not closed
        stdout, stderr = process.stdout.read(), process.stderr.read()
        record(b"a@b\n", (), code, stdout, stderr)
        assert (code, stdout, stderr) == (0, sliced("a", "b"), b"")
    finally:
        process.kill()
        process.communicate()


def test_prompt_is_flushed_before_waiting_for_input():
    process = subprocess.Popen(
        command(),
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        env=environment(),
    )
    try:
        seen = b""
        deadline = time.monotonic() + TIMEOUT
        while len(seen) < len(PROMPT):
            ready, _, _ = select.select([process.stdout], [], [], deadline - time.monotonic())
            assert ready, f"no prompt before input was sent; saw {seen!r}"
            chunk = os.read(process.stdout.fileno(), 1024)
            assert chunk, f"stdout closed early; saw {seen!r}"
            seen += chunk
        assert seen == PROMPT
        assert process.poll() is None, "the tool did not wait for input"
        rest, stderr = process.communicate(b"a@b\n", timeout=TIMEOUT)
        record(b"a@b\n", (), process.returncode, seen + rest, stderr)
        assert (process.returncode, seen + rest, stderr) == (0, sliced("a", "b"), b"")
    finally:
        process.kill()
        process.communicate()


def test_long_line_is_not_truncated():
    username, domain = "u" * 500_000, "d" * 500_000
    assert_success(f"{username}@{domain}\n".encode(), sliced(username, domain))


# --- Python-compatible trimming ----------------------------------------------


def test_trims_every_python_whitespace_character():
    for space in PYTHON_WHITESPACE:
        if space == "\n":  # ends the line, so it cannot lead one
            continue
        line = f"{space}{space}a@b.com{space}{space}\n"
        assert_success(line.encode("utf-8"), sliced("a", "b.com"))


def test_trims_mixed_whitespace_run():
    padding = "".join(c for c in PYTHON_WHITESPACE if c != "\n")
    assert_success(f"{padding}a@b.com{padding}\n".encode("utf-8"), sliced("a", "b.com"))


def test_keeps_characters_python_does_not_strip():
    for other in ["\x00", "\x08", "\x0e", "\x1b", "\x7f", "᠎", "​", "⁠", "﻿"]:
        assert_success(f"{other}a@b{other}\n".encode("utf-8"), sliced(other + "a", "b" + other))


def test_keeps_whitespace_inside_the_address():
    assert_success(
        "a b @c d\u0085e f\n".encode("utf-8"),
        sliced("a b ", "c d\u0085e f"),
    )


# --- encoding ----------------------------------------------------------------


def test_utf8_is_used_whatever_the_locale():
    username, domain = "josé\U0001f600", "exämple.日本"
    stdin = f"{username}@{domain}\n".encode("utf-8")
    for locale in ("C", "POSIX", "C.UTF-8"):
        assert_success(stdin, sliced(username, domain), locale=locale)


def test_invalid_utf8_on_first_line_fails():
    bad_lines = [
        b"a\xff@b\n",  # never a valid byte
        b"a@b\xc3\n",  # truncated sequence
        b"a@\xc0\xafb\n",  # overlong encoding
        b"a@\xed\xa0\x80b\n",  # encoded surrogate
        b"jos\xe9@example.com\n",  # Latin-1
        b"abc\x80",  # stray continuation byte, no newline, no @
    ]
    for locale in ("C", "C.UTF-8"):
        for line in bad_lines:
            assert_failure_with_message(*run_cli(line, locale=locale))


def test_invalid_utf8_after_first_line_is_ignored():
    for locale in ("C", "C.UTF-8"):
        assert_success(b"a@b\n\xff\xfe\n", sliced("a", "b"), locale=locale)


# --- arguments ---------------------------------------------------------------


def test_command_line_arguments_are_ignored():
    for args in (["--help"], ["--version"], ["-x", "--unknown=1"], ["other@example.com"]):
        assert_success(b"a@b\n", sliced("a", "b"), args=args)


def test_argument_is_not_used_in_place_of_stdin():
    assert_failure_with_message(*run_cli(b"", args=["other@example.com"]))
