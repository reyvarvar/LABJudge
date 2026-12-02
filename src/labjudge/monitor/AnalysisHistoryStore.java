package labjudge.monitor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import labjudge.model.AnalysisSnapshot;

public final class AnalysisHistoryStore {
    private final Path file;
    public AnalysisHistoryStore(Path file) { this.file = file; }
    public synchronized void append(String project, int score, int findings) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        String key = Base64.getUrlEncoder().encodeToString(project.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Files.writeString(file, Instant.now() + "\t" + key + "\t" + score + "\t" + findings + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
    public synchronized List<AnalysisSnapshot> read() throws IOException {
        if (!Files.exists(file)) return List.of();
        var snapshots = new ArrayList<AnalysisSnapshot>();
        try (var lines = Files.lines(file)) {
            lines.forEach(line -> {
                try {
                    String[] parts = line.split("\t", -1);
                    if (parts.length == 4) snapshots.add(new AnalysisSnapshot(Instant.parse(parts[0]),
                            new String(Base64.getUrlDecoder().decode(parts[1]), java.nio.charset.StandardCharsets.UTF_8),
                            Integer.parseInt(parts[2]), Integer.parseInt(parts[3])));
                } catch (IllegalArgumentException | java.time.format.DateTimeParseException ignored) {
                    // Skip a damaged record and continue reading other snapshots.
                }
            });
        }
        Collections.reverse(snapshots);
        return List.copyOf(snapshots);
    }
}
