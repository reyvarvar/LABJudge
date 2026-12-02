package labjudge.analyzer;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreeScanner;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import labjudge.model.CodeIssue;
import labjudge.model.EvidenceStatus;
import labjudge.model.JavaType;
import labjudge.model.MethodMetric;
import labjudge.model.OopEvidence;
import labjudge.model.QualityCategory;
import labjudge.model.Severity;
import labjudge.model.SourceFile;

public final class AstScan extends TreeScanner<Void, Void> {
    private final CompilationUnitTree unit;
    private final SourcePositions positions;
    private final SourceFile input;
    private final List<CodeIssue> findings;
    private final List<OopEvidence> evidence;
    private final List<JavaType> types;
    private final List<MethodMetric> metrics;
    private final List<AnalysisRule> rules;
    private final List<Tree.Kind> structure = new ArrayList<>();
    private final Deque<Tree> ancestors = new ArrayDeque<>();
    private final Deque<String> owners = new ArrayDeque<>();
    private final Deque<Set<String>> stringScopes = new ArrayDeque<>();
    private final Map<String, Set<String>> hierarchy;

    AstScan(CompilationUnitTree unit, SourcePositions positions, SourceFile input, List<CodeIssue> findings,
         List<OopEvidence> evidence, List<JavaType> types, List<MethodMetric> metrics, List<AnalysisRule> rules, Map<String, Set<String>> hierarchy) {
        this.unit = unit;
        this.positions = positions;
        this.input = input;
        this.findings = findings;
        this.evidence = evidence;
        this.types = types;
        this.metrics = metrics;
        this.rules = rules;
        this.hierarchy = hierarchy;
        stringScopes.push(new HashSet<>());
    }

    @Override public Void scan(Tree tree, Void unused) {
        if (tree == null) return null;
        if (BRANCHES.contains(tree.getKind()) || STRUCTURES.contains(tree.getKind()))
            structure.add(tree.getKind());
        boolean owner = tree instanceof ClassTree;
        if (tree instanceof ClassTree ct) owners.push(ct.getSimpleName().toString());
        boolean scope = owner || tree instanceof MethodTree || tree instanceof BlockTree || tree instanceof LambdaExpressionTree;
        if (scope) stringScopes.push(new HashSet<>());
        if (tree instanceof ClassTree ct) {
            for (Tree member : ct.getMembers()) {
                if (member instanceof VariableTree var && var.getType() != null
                        && rawType(var.getType().toString()).equals("String"))
                    stringScopes.peek().add(var.getName().toString());
            }
        }
        for (AnalysisRule rule : rules) rule.inspect(tree, this);
        ancestors.push(tree);
        try { return super.scan(tree, unused); }
        finally {
            ancestors.pop();
            if (owner) owners.pop();
            if (scope) stringScopes.pop();
        }
    }

    List<Tree.Kind> structure() { return List.copyOf(structure); }
    public String file() { return input.getName(); }
    public String owner() { return Objects.toString(owners.peek(), ""); }
    String packageName() { return Objects.toString(unit.getPackageName(), ""); }
    Tree parent() { return ancestors.peek(); }
    java.util.stream.Stream<Tree> ancestors() { return ancestors.stream(); }
    Set<String> parentsOf(String type) { return hierarchy.getOrDefault(type, Set.of()); }
    void addType(JavaType type) { types.add(type); }
    void addMetric(MethodMetric metric) { metrics.add(metric); }
    void declareString(String name) { stringScopes.peek().add(name); }
    boolean isString(String name) { return stringScopes.stream().anyMatch(scope -> scope.contains(name)); }

    private long line(long offset) { return offset < 0 ? 1 : unit.getLineMap().getLineNumber(offset); }
    public long line(Tree tree) { return line(positions.getStartPosition(unit, tree)); }
    public long length(Tree tree) {
        long end = positions.getEndPosition(unit, tree);
        return end < 0 ? 1 : Math.max(1, line(Math.max(0, end - 1)) - line(tree) + 1);
    }
    public void issue(Tree tree, String id, Severity severity, QualityCategory category, String message, String fix) {
        findings.add(new CodeIssue(id, severity, category, input.getName(), line(tree), message, fix));
    }
    public void evidence(Tree tree, String topic, EvidenceStatus status, String explanation) {
        long start = positions.getStartPosition(unit, tree);
        String snippet = start < 0 ? "" : input.code().substring((int) start,
                snippetEnd(input.code(), (int) start)).strip();
        evidence.add(new OopEvidence(topic, status, Objects.toString(owners.peek(), ""), input.getName(),
                line(tree), snippet, explanation));
    }
    void hit(Tree tree, String topic, String explanation) {
        evidence(tree, topic, EvidenceStatus.DETECTED, explanation);
    }
    private static int snippetEnd(String source, int start) {
        int end = Math.min(source.length(), start + 240);
        for (int i = start; i < end; i++) {
            char ch = source.charAt(i);
            if (ch == '\n' || ch == '\r') return i;
        }
        return end;
    }

    void comments() {
        var matcher = TODO.matcher(input.code());
        while (matcher.find()) if (matcher.group().startsWith("/") &&
                (matcher.group().contains("TODO") || matcher.group().contains("FIXME"))) {
            findings.add(new CodeIssue("TODO", Severity.INFO, QualityCategory.READABILITY, input.getName(),
                    line(matcher.start()), "Unresolved TODO or FIXME", "Resolve or track the work."));
        }
    }

    static final Set<Tree.Kind> BRANCHES = EnumSet.of(Tree.Kind.IF, Tree.Kind.FOR_LOOP,
            Tree.Kind.ENHANCED_FOR_LOOP, Tree.Kind.WHILE_LOOP, Tree.Kind.DO_WHILE_LOOP,
            Tree.Kind.CASE, Tree.Kind.CATCH, Tree.Kind.CONDITIONAL_EXPRESSION,
            Tree.Kind.CONDITIONAL_AND, Tree.Kind.CONDITIONAL_OR);
    private static final Set<Tree.Kind> STRUCTURES = EnumSet.of(Tree.Kind.CLASS, Tree.Kind.INTERFACE,
            Tree.Kind.ENUM, Tree.Kind.RECORD, Tree.Kind.METHOD, Tree.Kind.TRY,
            Tree.Kind.SWITCH, Tree.Kind.RETURN);

    private static final Pattern TODO = Pattern.compile("//[^\\r\\n]*|/\\*[\\s\\S]*?\\*/|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'");

    static String rawType(String type) {
        int generic = type.indexOf('<');
        String base = generic < 0 ? type : type.substring(0, generic);
        return base.substring(base.lastIndexOf('.') + 1);
    }
}
