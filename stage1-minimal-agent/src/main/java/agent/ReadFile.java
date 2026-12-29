package agent;

import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/** read_file tool: reads a small text file, only from inside the sandbox directory. */
@JsonClassDescription(
        "Reads the full content of one text file in the sandbox directory. "
        + "Use it when the user asks what a file says, or when answering requires the content of a file. "
        + "Do not use it for questions that involve no specific file. It cannot list directories or write files. "
        + "It only accepts paths relative to the sandbox directory, and the file must be UTF-8 text no larger than 10 KB.")
public class ReadFile {

    private static final Path SANDBOX = Path.of("sandbox");
    private static final long MAX_BYTES = 10 * 1024;

    @JsonPropertyDescription("File path relative to the sandbox directory, for example hello.txt or notes/todo.txt.")
    public String path;

    public String execute() {
        return execute(SANDBOX);
    }

    /** Throws IllegalArgumentException when the file may not or cannot be read. */
    String execute(Path root) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("path is missing");
        }
        try {
            // toRealPath resolves ".." and symlinks, so check only after resolving.
            Path realRoot = root.toRealPath();
            Path target = realRoot.resolve(path).toRealPath();
            if (!target.startsWith(realRoot)) {
                throw new IllegalArgumentException("only files inside the sandbox directory can be read");
            }
            if (!Files.isRegularFile(target)) {
                throw new IllegalArgumentException("not a regular file: " + path);
            }
            if (Files.size(target) > MAX_BYTES) {
                throw new IllegalArgumentException("file is larger than 10 KB: " + path);
            }
            return Files.readString(target);
        } catch (NoSuchFileException e) {
            throw new IllegalArgumentException("file not found: " + path, e);
        } catch (IOException e) {
            // The raw message may contain absolute local paths; keep it out of the reply.
            throw new IllegalArgumentException("cannot read file: " + path, e);
        }
    }
}
