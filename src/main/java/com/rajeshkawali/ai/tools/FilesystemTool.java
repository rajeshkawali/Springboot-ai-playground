package com.rajeshkawali.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Every operation is confined to one sandbox directory - {@link #resolveSafely} normalizes the
 * requested path and rejects anything that resolves outside the sandbox root, which is how this
 * avoids being a path-traversal vulnerability (e.g. a filename like {@code ../../../etc/passwd}).
 * A real "filesystem tool" handed to a model should never have unrestricted disk access.
 */
@Component
public class FilesystemTool {

    private final Path sandboxRoot;

    public FilesystemTool(@Value("${app.tools.filesystem.sandbox-dir:./data/tool-sandbox}") String sandboxDir)
            throws IOException {
        this.sandboxRoot = Path.of(sandboxDir).toAbsolutePath().normalize();
        Files.createDirectories(sandboxRoot);
    }

    @Tool(description = "List file names available in the sandboxed tool directory")
    public String listFiles() {
        try (Stream<Path> stream = Files.list(sandboxRoot)) {
            List<String> names = stream.map(p -> p.getFileName().toString()).sorted().toList();
            return names.isEmpty() ? "The sandbox directory is empty." : String.join(", ", names);
        } catch (IOException ex) {
            return "Could not list files: " + ex.getMessage();
        }
    }

    @Tool(description = "Read the text content of a file in the sandboxed tool directory")
    public String readFile(@ToolParam(description = "file name, no path separators") String filename) {
        Path target = resolveSafely(filename);
        if (target == null) {
            return "Access denied: the file must stay inside the sandbox directory.";
        }
        try {
            if (!Files.exists(target)) {
                return "File not found: " + filename;
            }
            return Files.readString(target);
        } catch (IOException ex) {
            return "Could not read file: " + ex.getMessage();
        }
    }

    @Tool(description = "Write text content to a file in the sandboxed tool directory, creating or overwriting it")
    public String writeFile(
            @ToolParam(description = "file name, no path separators") String filename,
            @ToolParam(description = "text content to write") String content) {
        Path target = resolveSafely(filename);
        if (target == null) {
            return "Access denied: the file must stay inside the sandbox directory.";
        }
        try {
            Files.writeString(target, content);
            return "Wrote " + content.length() + " characters to " + filename;
        } catch (IOException ex) {
            return "Could not write file: " + ex.getMessage();
        }
    }

    private Path resolveSafely(String filename) {
        Path candidate = sandboxRoot.resolve(filename).normalize();
        return candidate.startsWith(sandboxRoot) ? candidate : null;
    }
}
