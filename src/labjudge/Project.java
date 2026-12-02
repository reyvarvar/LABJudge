package labjudge;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

record Project(Path location, Map<String, String> sources) {
    private static final long LIMIT = 32L * 1024 * 1024;
    private static final Set<String> IGNORED =
            Set.of(".git", ".idea", ".vscode", "bin", "build", "out", "target");

    Project {
        sources = Collections.unmodifiableMap(new TreeMap<>(sources));
    }

    static Project load(Path location) throws IOException {
        location = location.toAbsolutePath().normalize();
        var sources = new TreeMap<String, String>();
        long remaining = LIMIT;
        if (Files.isDirectory(location)) {
            try (var paths = Files.walk(location)) {
                var iterator = paths.iterator();
                while (iterator.hasNext()) {
                    Path file = iterator.next();
                    Path relative = location.relativize(file);
                    if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                            || !isSource(relative)) continue;
                    try (var input = Files.newInputStream(file)) {
                        remaining -= read(input, relative.toString(), remaining, sources);
                    }
                }
            } catch (UncheckedIOException ex) {
                throw ex.getCause();
            }
        } else if (location.toString().endsWith(".zip")) {
            try (var zip = new ZipFile(location.toFile(), StandardCharsets.UTF_8)) {
                var entries = zip.entries();
                int count = 0;
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (++count > 20_000) throw new IOException("Too many ZIP entries");
                    String name = entry.getName().replace('\\', '/');
                    Path relative = Path.of(name);
                    if (relative.isAbsolute() || name.matches("^[A-Za-z]:.*")
                            || Arrays.asList(name.split("/")).contains(".."))
                        throw new IOException("Unsafe ZIP entry: " + name);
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
        if (sources.isEmpty()) throw new IOException("The project contains no Java files");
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
