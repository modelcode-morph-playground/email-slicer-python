package io.github.avimax37.emailslicer;

import java.util.Optional;

/** Splits an already-trimmed email address at its first {@code @}. */
final class Slicer {

    /** The two halves of an address; either one may be empty. */
    record Address(String username, String domain) {
    }

    private Slicer() {
    }

    /**
     * Splits the given text at the first {@code @}.
     *
     * @param email the text to split, already trimmed
     * @return the username and domain, or empty if the text contains no {@code @}
     */
    static Optional<Address> slice(String email) {
        int at = email.indexOf('@');
        if (at < 0) {
            return Optional.empty();
        }
        return Optional.of(new Address(email.substring(0, at), email.substring(at + 1)));
    }
}
