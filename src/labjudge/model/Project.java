package labjudge.model;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import labjudge.exception.InvalidProjectException;

public record Project(Path location, Map<String, String> sources) {
    private static final long LIMIT = 32L * 1024 * 1024;
    private static final Set<String> IGNORED =
            Set.of(".git", ".idea", ".vscode", "bin", "build", "out", "target");

    public Project {
        sources = Collections.unmodifiableMap(new TreeMap<>(sources));
    }

    public static Project load(Path location) throws IOException {
        location = location.toAbsolutePath().normalize();
        var sources = new TreeMap<String, String>();
        long remaining = LIMIT;
        if (Files.isDirectory(location)) {
            Path root = location;
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                private long budget = LIMIT;

                @Override public FileVisitResult preVisitDirectory(Path directory,
                        java.nio.file.attribute.BasicFileAttributes attrs) {
                    return !directory.equals(root) && IGNORED.contains(directory.getFileName().toString())
                            ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override public FileVisitResult visitFile(Path file,
                        java.nio.file.attribute.BasicFileAttributes attrs) throws IOException {
                    Path relative = root.relativize(file);
                    if (attrs.isRegularFile() && isSource(relative)) {
                        try (var input = Files.newInputStream(file)) {
                            budget -= read(input, relative.toString(), budget, sources);
                        }
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } else if (location.toString().endsWith(".zip")) {
            try (var zip = new ZipFile(location.toFile(), StandardCharsets.UTF_8)) {
                var entries = zip.entries();
                int count = 0;
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (++count > 20_000) throw new IOException("Too many ZIP entries");
                    String name = entry.getName().replace('\\', '/');
                    if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")
                            || Arrays.asList(name.split("/")).contains("..")) {
                        throw new IOException("Unsafe ZIP entry: " + name);
                    }
                    Path relative = Path.of(name);
                    if (!entry.isDirectory() && isSource(relative)) {
                        try (var input = zip.getInputStream(entry)) {
                            remaining -= read(input, relative.normalize().toString(), remaining, sources);
                        }
                    }
                }
            } catch (InvalidPathException ex) {
                throw new IOException("Invalid ZIP path", ex);
            }
        } else if (isSource(location.getFileName())) {
            try (var input = Files.newInputStream(location)) {
                read(input, location.getFileName().toString(), remaining, sources);
            }
        }
        if (sources.isEmpty()) throw new InvalidProjectException("The project contains no Java files");
        if (sources.values().stream().allMatch(String::isBlank))
            throw new InvalidProjectException("All Java source files are empty.");
        return new Project(location, sources);
    }

    private static boolean isSource(Path path) {
        for (Path part : path) if (IGNORED.contains(part.toString())) return false;
        return path.toString().endsWith(".java");
    }

    private static int read(InputStream input, String name, long remaining,
                            Map<String, String> sources) throws IOException {
        byte[] bytes = input.readNBytes((int) remaining + 1);
        if (bytes.length > remaining) throw new IOException("Java sources exceed 32 MiB");
        if (sources.putIfAbsent(name, new String(bytes, StandardCharsets.UTF_8)) != null)
            throw new IOException("Duplicate source path: " + name);
        return bytes.length;
    }
}
