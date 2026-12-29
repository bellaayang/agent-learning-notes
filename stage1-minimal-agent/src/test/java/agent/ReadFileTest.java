package agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReadFileTest {

    @TempDir
    Path temp;

    private Path root;

    @BeforeEach
    void createFiles() throws IOException {
        root = Files.createDirectory(temp.resolve("sandbox"));
        Files.writeString(root.resolve("hello.txt"), "Hello");
        Files.writeString(temp.resolve("secret.txt"), "secret");
    }

    private String read(String path) {
        ReadFile tool = new ReadFile();
        tool.path = path;
        return tool.execute(root);
    }

    private void assertRejected(String path) {
        assertThrows(IllegalArgumentException.class, () -> read(path));
    }

    @Test
    void readsFileInsideRoot() {
        assertEquals("Hello", read("hello.txt"));
    }

    @Test
    void rejectsPathsThatLeaveRoot() {
        assertRejected("../secret.txt");
        assertRejected(temp.resolve("secret.txt").toString());
    }

    @Test
    void rejectsSymlinkPointingOutside() throws IOException {
        Files.createSymbolicLink(root.resolve("link.txt"), temp.resolve("secret.txt"));
        assertRejected("link.txt");
    }

    @Test
    void rejectsMissingFileDirectoryAndBlankPath() {
        assertRejected("nope.txt");
        assertRejected(".");
        assertRejected("");
        assertRejected(null);
    }

    @Test
    void rejectsLargeFile() throws IOException {
        Files.writeString(root.resolve("big.txt"), "a".repeat(10 * 1024 + 1));
        assertRejected("big.txt");
    }
}
