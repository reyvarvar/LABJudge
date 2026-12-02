package labjudge.analyzer;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import labjudge.exception.SourceParsingException;
import labjudge.model.AnalysisResult;
import labjudge.model.CodeIssue;
import labjudge.model.JavaType;
import labjudge.model.MethodMetric;
import labjudge.model.OopEvidence;
import labjudge.model.Project;
import labjudge.model.QualityCategory;
import labjudge.model.Severity;
import labjudge.model.SourceFile;

public final class AstParser {
    AnalysisResult parse(Project project, List<AnalysisRule> rules) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IOException("Run LabJudge with a full JDK");
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        var findings = new ArrayList<CodeIssue>();
        var evidence = new ArrayList<OopEvidence>();
        var types = new ArrayList<JavaType>();
        var metrics = new ArrayList<MethodMetric>();
        var structures = new TreeMap<String, List<Tree.Kind>>();
        try (var files = compiler.getStandardFileManager(diagnostics, null, null)) {
            var inputs = project.sources().entrySet().stream()
                    .map(e -> new SourceFile(e.getKey(), e.getValue())).toList();
            var byUri = new HashMap<URI, SourceFile>();
            for (SourceFile input : inputs) byUri.put(input.toUri(), input);
            var task = (JavacTask) compiler.getTask(null, files, diagnostics,
                    List.of("--release", "17", "-proc:none"), null, inputs);
            var positions = Trees.instance(task).getSourcePositions();
            var units = new ArrayList<CompilationUnitTree>();
            for (CompilationUnitTree unit : task.parse()) units.add(unit);
            var hierarchy = new HashMap<String, Set<String>>();
            for (var unit : units) {
                new TreeScanner<Void, Void>() {
                    @Override public Void visitClass(ClassTree type, Void unused) {
                        var parents = hierarchy.computeIfAbsent(type.getSimpleName().toString(),
                                key -> new HashSet<>());
                        if (type.getExtendsClause() != null) parents.add(AstScan.rawType(type.getExtendsClause().toString()));
                        type.getImplementsClause().forEach(parent -> parents.add(AstScan.rawType(parent.toString())));
                        return super.visitClass(type, unused);
                    }
                }.scan(unit, null);
            }
            for (CompilationUnitTree unit : units) {
                SourceFile input = byUri.get(unit.getSourceFile().toUri());
                assert input != null : "Parsed source must match its in-memory input";
                var scan = new AstScan(unit, positions, input, findings, evidence, types, metrics, rules, hierarchy);
                scan.scan(unit, null);
                scan.comments();
                structures.put(input.getName(), scan.structure());
            }
        } catch (IOException ex) {
            throw new SourceParsingException(ex);
        }
        for (var issue : diagnostics.getDiagnostics()) {
            if (issue.getKind() == Diagnostic.Kind.ERROR) {
                findings.add(new CodeIssue("JAVA_PARSE", Severity.HIGH, QualityCategory.CORRECTNESS,
                        issue.getSource() == null ? "" : issue.getSource().getName(),
                        issue.getLineNumber(), issue.getMessage(Locale.ROOT), "Correct the Java syntax."));
            }
        }
        return new AnalysisResult(findings, evidence, types, metrics, structures);
    }
}
