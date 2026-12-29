package agent;

import com.fasterxml.jackson.annotation.JsonClassDescription;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** search_files tool: keyword search over the text files in the sandbox. */
@JsonClassDescription(
        "Searches all text files in the sandbox directory for a keyword, ignoring case. "
        + "Use it when you need information that may be in the user's files but you do not know which file. "
        + "Do not use it for general knowledge or calculations; use read_file when you already know the path. "
        + "It returns at most 10 matching lines, each with its file path, line number and 2 lines of context. "
        + "It matches the exact text only, so try a shorter keyword if nothing is found.")
public class SearchFiles {

    private static final Path SANDBOX = Path.of("sandbox");
    private static final long MAX_FILE_BYTES = 200 * 1024;
    private static final int MAX_MATCHES = 10;
    private static final int CONTEXT_LINES = 2;

    @JsonPropertyDescription("Keyword or short phrase to look for, for example agent loop.")
    public String query;

    public String execute() {
        return execute(SANDBOX);
    }

    String execute(Path root) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query is missing");
        }
        String needle = query.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (Path file : searchableFiles(root)) {
            List<String> lines = readLines(file);
            for (int i = 0; i < lines.size(); i++) {
                if (!lines.get(i).toLowerCase(Locale.ROOT).contains(needle)) {
                    continue;
                }
                if (matches.size() == MAX_MATCHES) {
                    return String.join("\n\n", matches) + "\n\n(more matches not shown; use a narrower query)";
                }
                matches.add(format(root.relativize(file), lines, i));
            }
        }
        return matches.isEmpty() ? "no matches for: " + query : String.join("\n\n", matches);
    }

    /** Regular files only; symlinks are skipped so the search cannot leave the root. */
    private static List<Path> searchableFiles(Path root) {
        try (Stream<Path> paths = Files.walk(root)) {
            return paths
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> path.toFile().length() <= MAX_FILE_BYTES)
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot search the sandbox directory", e);
        }
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (CharacterCodingException e) {
            return List.of(); // not a UTF-8 text file
        } catch (IOException e) {
            throw new IllegalArgumentException("cannot read file: " + file.getFileName(), e);
        }
    }

    private static String format(Path file, List<String> lines, int index) {
        int from = Math.max(0, index - CONTEXT_LINES);
        int to = Math.min(lines.size(), index + CONTEXT_LINES + 1);
        return file + ":" + (index + 1) + "\n" + String.join("\n", lines.subList(from, to));
    }
}
