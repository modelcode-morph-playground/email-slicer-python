package io.github.avimax37.emailslicer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class SlicerTest {

    @Test
    void splitsNormalAddress() {
        assertSplit("avimax37@gmail.com", "avimax37", "gmail.com");
    }

    @Test
    void splitsAtFirstOfSeveralAtSigns() {
        assertSplit("a@b@c", "a", "b@c");
    }

    @Test
    void allowsEmptyUsername() {
        assertSplit("@gmail.com", "", "gmail.com");
    }

    @Test
    void allowsEmptyDomain() {
        assertSplit("avimax37@", "avimax37", "");
    }

    @Test
    void allowsBothPartsEmpty() {
        assertSplit("@", "", "");
    }

    @Test
    void rejectsTextWithoutAtSign() {
        assertEquals(Optional.empty(), Slicer.slice("abc"));
    }

    @Test
    void rejectsEmptyText() {
        assertEquals(Optional.empty(), Slicer.slice(""));
    }

    private static void assertSplit(String email, String username, String domain) {
        assertEquals(Optional.of(new Slicer.Address(username, domain)), Slicer.slice(email));
    }
}
