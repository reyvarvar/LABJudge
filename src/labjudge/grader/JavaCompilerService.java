package labjudge.grader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import labjudge.exception.CompilationException;
import labjudge.model.CompilationResult;
import labjudge.model.Project;
import labjudge.model.SourceFile;

public final class JavaCompilerService {
    public static CompilationResult compile(Project project, Path output) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new CompilationException("Run LabJudge with a full JDK");
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            var inputs = project.sources().entrySet().stream()
                    .map(e -> new SourceFile(e.getKey(), e.getValue())).toList();
            boolean success = compiler.getTask(null, files, diagnostics,
                    List.of("--release", "17", "-proc:none", "-classpath", output.toString(), "-d", output.toString()),
                    null, inputs).call();
            return new CompilationResult(success, diagnostics.getDiagnostics().stream().map(d ->
                    d.getKind() + " " + (d.getSource() == null ? "" : d.getSource().getName())
                    + ":" + d.getLineNumber() + " " + d.getMessage(Locale.ROOT)).toList());
        }
    }
}
