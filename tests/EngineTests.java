package labjudge;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

public final class EngineTests {
    private static final Grader.TestCase DOUBLE = new Grader.TestCase("Double", "5\n", "10",
            1800, 1, Grader.Comparison.NORMALIZED_WHITESPACE);
    private static int passed;

    public static void main(String[] args) throws Exception {
        if (!EngineTests.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        Path temp = Files.createTempDirectory("labjudge-tests-");
        try {
            test("project import and ZIP validation", () -> projectImport(temp));
            test("AST findings, scoring and partial parsing", EngineTests::analysis);
            test("token, exact and structural similarity", EngineTests::similarity);
            test("compiler, grader and cleanup", EngineTests::grader);
            test("parallel batch grading and rubric", EngineTests::batch);
            test("live directory monitoring", () -> monitor(temp));
            test("CSV, HTML, history and PNG", () -> reports(temp));
            test("LabJudge source self-analysis", EngineTests::selfAnalysis);
            System.out.println(passed + " suites passed");
        } finally {
            try (var paths = Files.walk(temp)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static void projectImport(Path temp) throws Exception {
        Path root = Files.createDirectory(temp.resolve("project with spaces"));
        Path nested = Files.createDirectories(root.resolve("a/b"));
        Files.writeString(nested.resolve("Item.java"), "package a.b; class Item {}");
        Path ignore = Files.createDirectory(root.resolve("out"));
        Files.writeString(ignore.resolve("Ignore.java"), "class Ignore {}");
        assert Project.load(root).sources().size() == 1;
        assert Project.load(nested.resolve("Item.java")).sources().size() == 1;
        Path zip = temp.resolve("sample.zip");
        writeZip(zip, "src/Item.java");
        assert Project.load(zip).sources().containsKey(Path.of("src", "Item.java").toString());
        for (String unsafe : List.of("../Escape.java", "src/../../Escape.java", "/Escape.java", "C:\\Escape.java")) {
            writeZip(zip, unsafe);
            try {
                Project.load(zip);
                throw new AssertionError("Unsafe ZIP accepted: " + unsafe);
            } catch (IOException expected) {
                assert expected.getMessage().contains("Unsafe");
            }
        }
    }

    private static void writeZip(Path file, String name) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write("class Item {}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private static void analysis() throws Exception {
        var analyzer = new Analysis.JavaAnalyzer();
        var good = analyzer.analyze(Project.load(Path.of("samples/A")));
        var bad = analyzer.analyze(Project.load(Path.of("samples/B")));
        assert good.evidence().stream().anyMatch(e -> e.topic().equals("Encapsulation") && e.line() > 0);
        assert good.evidence().stream().anyMatch(e -> e.topic().equals("Polymorphism")
                && e.status() == Analysis.Status.DETECTED);
        assert bad.findings().stream().map(Analysis.Finding::rule).toList()
                .containsAll(List.of("STRING_IDENTITY", "PUBLIC_FIELD", "EMPTY_CATCH", "TODO"));
        assert bad.metrics().get(0).complexity() > 1;
        assert bad.score(null, Analysis.WEIGHTS) < good.score(null, Analysis.WEIGHTS);
        assert !good.scores(null).containsKey(Analysis.Category.CORRECTNESS);
        var broken = analyzer.analyze(new Project(Path.of("."), Map.of("Broken.java",
                "class Broken { void bad( { } }")));
        assert broken.findings().stream().anyMatch(f -> f.rule().equals("JAVA_PARSE"));
        assert !broken.types().isEmpty();
    }

    private static void similarity() throws Exception {
        Project project = Project.load(Path.of("samples/C"));
        var docs = Batch.documents(project, new Analysis.JavaAnalyzer().analyze(project), "");
        var matches = Similarity.compare(docs, List.of(), .9);
        assert matches.size() == 1;
        assert matches.get(0).tokens() == 1 && matches.get(0).structure() == 1;
        var first = docs.get(0);
        var duplicate = new Similarity.Document("duplicate", first.code(), first.structure());
        assert Similarity.compare(List.of(first, duplicate), List.of(), 1).get(0).exact();
        assert Similarity.compare(List.of(first, duplicate), List.of(first), .5).isEmpty();
    }

    private static void grader() throws Exception {
        var before = temporaryCompilations();
        var cases = new LinkedHashMap<String, Grader.Status>();
        cases.put("accepted", Grader.Status.ACCEPTED);
        cases.put("wrong", Grader.Status.WRONG_ANSWER);
        cases.put("compile-error", Grader.Status.COMPILE_ERROR);
        cases.put("runtime-error", Grader.Status.RUNTIME_ERROR);
        cases.put("timeout", Grader.Status.TIME_LIMIT_EXCEEDED);
        for (var entry : cases.entrySet()) {
            var result = Grader.grade(Project.load(Path.of("samples/D", entry.getKey())), "Main", List.of(DOUBLE), true);
            assert result.outcomes().get(0).status() == entry.getValue() : result;
        }
        var accepted = Project.load(Path.of("samples/D/accepted"));
        assert Grader.grade(accepted, "Main", List.of(DOUBLE), false).outcomes().get(0).status()
                == Grader.Status.NOT_EXECUTED;
        var verbose = new Project(Path.of("."), Map.of("Main.java",
                "public class Main { public static void main(String[] a) { System.out.print(\"a\".repeat(200000)); } }"));
        assert Grader.grade(verbose, "Main", List.of(DOUBLE), true).outcomes().get(0).status()
                == Grader.Status.OUTPUT_LIMIT_EXCEEDED;
        assert temporaryCompilations().equals(before);
    }

    private static Set<Path> temporaryCompilations() throws IOException {
        try (var paths = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return new HashSet<>(paths.filter(p -> p.getFileName().toString().startsWith("labjudge-classes-")).toList());
        }
    }

    private static void batch() throws Exception {
        var progress = new ArrayList<Integer>();
        var rows = Batch.grade(List.of(Path.of("samples/D/accepted"), Path.of("samples/D/wrong")),
                "Main", List.of(DOUBLE), true, new Batch.Rubric(50, 20, 20, 10),
                Analysis.WEIGHTS, Set.copyOf(Analysis.TOPICS), (done, total) -> {
                    assert total == 2;
                    progress.add(done);
                });
        assert progress.equals(List.of(1, 2));
        assert rows.get(0).functional() == 100 && rows.get(1).functional() == 0;
        assert rows.get(0).score() > rows.get(1).score();
        try {
            new Batch.Rubric(50, 20, 20, 11);
            throw new AssertionError("Invalid weights accepted");
        } catch (Batch.InvalidRubricException expected) {
            assert !expected.getMessage().isEmpty();
        }
    }

    private static void monitor(Path temp) throws Exception {
        Path folder = Files.createDirectory(temp.resolve("watch"));
        var active = new Semaphore(0);
        var failure = new java.util.concurrent.atomic.AtomicReference<IOException>();
        try (var monitor = new Monitor(folder, active::release, failure::set)) {
            monitor.pause(true);
            Files.writeString(folder.resolve("One.java"), "class One {}");
            assert !active.tryAcquire(700, TimeUnit.MILLISECONDS);
            monitor.pause(false);
            assert active.tryAcquire(3, TimeUnit.SECONDS);
            Path nested = Files.createDirectory(folder.resolve("nested"));
            Files.writeString(nested.resolve("Two.java"), "class Two {}");
            assert active.tryAcquire(3, TimeUnit.SECONDS);
            assert failure.get() == null;
        }
    }

    private static void reports(Path temp) throws Exception {
        List<List<String>> rows = List.of(List.of("Column"), List.of(" =SUM(1,2)", "<script>\"&"));
        Path csv = temp.resolve("report.csv"), html = temp.resolve("report.html"), png = temp.resolve("uml.png");
        for (var entry : Map.of(csv, new Reports.Csv(), html, new Reports.Html()).entrySet())
            entry.getValue().export(entry.getKey(), rows);
        assert Files.readString(csv).contains("\"' =SUM(1,2)\"");
        assert Files.readString(html).contains("&lt;script&gt;&quot;&amp;");
        var history = new Reports.History(temp.resolve("history.tsv"));
        history.append("project\tname", 81, 4);
        history.append("project\tname", 93, 1);
        assert history.read().get(0).score() == 93 && history.read().get(1).project().equals("project\tname");
        var diagram = new Visuals.Uml(type -> {});
        diagram.setSize(640, 480);
        var analysis = new Analysis.JavaAnalyzer().analyze(Project.load(Path.of("samples/A")));
        diagram.setTypes(analysis.types());
        Visuals.png(diagram, png);
        assert ImageIO.read(png.toFile()).getWidth() == 640;
    }

    private static void selfAnalysis() throws Exception {
        Project project = Project.load(Path.of("src"));
        var result = new Analysis.JavaAnalyzer().analyze(project);
        assert result.types().stream().anyMatch(t -> t.name().equals("labjudge.LabJudge"));
        assert result.findings().stream().noneMatch(f -> f.rule().equals("JAVA_PARSE"));
        assert Grader.grade(project, "labjudge.LabJudge", List.of(), false).compilation().success();
    }

    private static void test(String name, Checked action) throws Exception {
        action.run();
        passed++;
        System.out.println("PASS " + name);
    }

    @FunctionalInterface
    private interface Checked { void run() throws Exception; }
}
