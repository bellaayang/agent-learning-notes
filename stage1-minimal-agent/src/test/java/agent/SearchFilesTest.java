package agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SearchFilesTest {

    @TempDir
    Path temp;

    private Path root;

    @BeforeEach
    void createRoot() throws IOException {
        root = Files.createDirectory(temp.resolve("sandbox"));
    }

    private String search(String query) {
        SearchFiles tool = new SearchFiles();
        tool.query = query;
        return tool.execute(root);
    }

    @Test
    void returnsFileLineAndContextIgnoringCase() throws IOException {
        Files.createDirectory(root.resolve("notes"));
        Files.writeString(root.resolve("notes/a.md"), "one\ntwo\nthree\nAgent Loop here\nfive\nsix\nseven\n");

        String result = search("agent loop");

        assertTrue(result.contains("notes/a.md:4"));
        assertTrue(result.contains("two"));
        assertTrue(result.contains("six"));
        assertFalse(result.contains("seven"));
    }

    @Test
    void saysWhenNothingMatches() {
        assertEquals("no matches for: zebra", search("zebra"));
    }

    @Test
    void stopsAtTenMatchesAndSaysSo() throws IOException {
        Files.writeString(root.resolve("many.txt"), "hit\n".repeat(25));

        String result = search("hit");

        assertTrue(result.contains("many.txt:10"));
        assertFalse(result.contains("many.txt:11"));
        assertTrue(result.contains("more matches"));
    }

    @Test
    void doesNotFollowSymlinksOutOfRoot() throws IOException {
        Files.writeString(temp.resolve("secret.txt"), "password");
        Files.createSymbolicLink(root.resolve("link.txt"), temp.resolve("secret.txt"));
        assertEquals("no matches for: password", search("password"));
    }

    @Test
    void skipsFilesThatAreNotUtf8() throws IOException {
        Files.write(root.resolve("binary.dat"), new byte[] {(byte) 0xff, (byte) 0xfe, 0x00});
        Files.writeString(root.resolve("ok.txt"), "needle");
        assertTrue(search("needle").contains("ok.txt:1"));
    }

    @Test
    void rejectsBlankQuery() {
        assertThrows(IllegalArgumentException.class, () -> search(" "));
        assertThrows(IllegalArgumentException.class, () -> search(null));
    }
}
