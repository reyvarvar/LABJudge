package labjudge;

import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.regex.Pattern;
import javax.tools.*;
import com.sun.source.tree.*;
import com.sun.source.util.*;

final class Analysis {
    enum Severity { INFO, LOW, MEDIUM, HIGH, CRITICAL }
    enum Category { CORRECTNESS, MAINTAINABILITY, OOP, RELIABILITY, READABILITY }
    enum Status { DETECTED, PARTIALLY_DETECTED, NOT_DETECTED, NEEDS_MANUAL_REVIEW }
    record Finding(String rule, Severity severity, Category category, String file, long line,
                   String message, String recommendation) {}
    record Evidence(String topic, Status status, String owner, String file, long line,
                    String snippet, String explanation) {}
    record Type(String name, String kind, String file, long line, List<String> members,
                Set<String> parents, Set<String> dependencies) {}
    record Metric(String owner, String method, int complexity, long lines, int parameters, int nesting) {}
    record Result(List<Finding> findings, List<Evidence> evidence, List<Type> types,
                  List<Metric> metrics, Map<String, List<Tree.Kind>> structures) {
        Map<Category, Integer> scores(Boolean compiled) {
            var scores = new EnumMap<Category, Integer>(Category.class);
            for (Category c : Category.values()) {
                if (c == Category.CORRECTNESS) {
                    if (compiled != null) scores.put(c, compiled ? 100 : 0);
                    continue;
                }
                int penalty = findings.stream().filter(f -> f.category() == c)
                        .mapToInt(f -> deduction(f.severity())).sum();
                scores.put(c, Math.max(0, 100 - penalty));
            }
            return scores;
        }

        int score(Boolean compiled, Map<Category, Integer> weights) {
            var scores = scores(compiled);
            int total = scores.keySet().stream().mapToInt(weights::get).sum();
            return total == 0 ? 0 : (int) Math.round(scores.entrySet().stream()
                    .mapToDouble(e -> e.getValue() * weights.get(e.getKey())).sum() / total);
        }
    }

    static int deduction(Severity severity) {
        return switch (severity) {
            case INFO -> 0;
            case LOW -> 2;
            case MEDIUM -> 5;
            case HIGH -> 10;
            case CRITICAL -> 20;
        };
    }

    static final Map<Category, Integer> WEIGHTS = Map.of(Category.CORRECTNESS, 25,
            Category.MAINTAINABILITY, 25, Category.OOP, 20, Category.RELIABILITY, 15,
            Category.READABILITY, 15);
    static final List<String> TOPICS = List.of("Encapsulation", "Abstraction", "Inheritance",
            "Polymorphism", "Interface", "Abstract Class", "String Processing", "Generics",
            "Collections", "Exception Handling", "Custom Exception", "Assertions", "File I/O",
            "Swing GUI", "Event Handling", "Multithreading", "Synchronization");
    private static final Pattern TODO = Pattern.compile("//[^\\r\\n]*|/\\*[\\s\\S]*?\\*/|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'");

    private static URI sourceUri(String name) {
        try {
            return new URI("mem", null, "/" + name.replace('\\', '/'), null);
        } catch (java.net.URISyntaxException ex) {
            throw new IllegalArgumentException("Invalid source path: " + name, ex);
        }
    }

    static final class Source extends SimpleJavaFileObject {
        final String name;
        final String code;
        Source(String name, String code) {
            super(sourceUri(name), Kind.SOURCE);
            this.name = name;
            this.code = code;
        }

        @Override public CharSequence getCharContent(boolean ignoreEncodingErrors) { return code; }
        @Override public String getName() { return name; }
        @Override public boolean isNameCompatible(String simpleName, Kind kind) {
            return kind == Kind.SOURCE && (name.equals(simpleName + ".java")
                    || name.replace('\\', '/').endsWith("/" + simpleName + ".java"));
        }
    }

    static final class SourceParsingException extends IOException {
        SourceParsingException(IOException cause) { super("Unable to read Java syntax", cause); }
    }

    interface CodeAnalyzer { Result analyze(Project project) throws IOException; }
    interface AnalysisRule { void inspect(Tree node, Scan scan); }
    abstract static class AbstractCodeAnalyzer implements CodeAnalyzer {
        final List<AnalysisRule> rules;
        AbstractCodeAnalyzer(List<AnalysisRule> rules) { this.rules = List.copyOf(rules); }
    }

    static final class JavaAnalyzer extends AbstractCodeAnalyzer {
        JavaAnalyzer() { super(List.of(Analysis::declarations, Analysis::reliability)); }

        @Override public Result analyze(Project project) throws IOException {
            JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
            if (compiler == null) throw new IOException("Run LabJudge with a full JDK");
            var diagnostics = new DiagnosticCollector<JavaFileObject>();
            var findings = new ArrayList<Finding>();
            var evidence = new ArrayList<Evidence>();
            var types = new ArrayList<Type>();
            var metrics = new ArrayList<Metric>();
            var structures = new TreeMap<String, List<Tree.Kind>>();
            try (var files = compiler.getStandardFileManager(diagnostics, null, null)) {
                var inputs = project.sources().entrySet().stream()
                        .map(e -> new Source(e.getKey(), e.getValue())).toList();
                var byUri = new HashMap<URI, Source>();
                for (Source input : inputs) byUri.put(input.toUri(), input);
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
                            if (type.getExtendsClause() != null) parents.add(rawType(type.getExtendsClause().toString()));
                            type.getImplementsClause().forEach(parent -> parents.add(rawType(parent.toString())));
                            return super.visitClass(type, unused);
                        }
                    }.scan(unit, null);
                }
                for (CompilationUnitTree unit : units) {
                    Source input = byUri.get(unit.getSourceFile().toUri());
                    assert input != null : "Parsed source must match its in-memory input";
                    var scan = new Scan(unit, positions, input, findings, evidence, types, metrics, rules, hierarchy);
                    scan.scan(unit, null);
                    scan.comments();
                    structures.put(input.name, List.copyOf(scan.structure));
                }
            } catch (IOException ex) {
                throw new SourceParsingException(ex);
            }
            for (var issue : diagnostics.getDiagnostics()) {
                if (issue.getKind() == Diagnostic.Kind.ERROR) {
                    findings.add(new Finding("JAVA_PARSE", Severity.HIGH, Category.CORRECTNESS,
                            issue.getSource() == null ? "" : issue.getSource().getName(),
                            issue.getLineNumber(), issue.getMessage(Locale.ROOT), "Correct the Java syntax."));
                }
            }
            return new Result(List.copyOf(findings), List.copyOf(evidence), List.copyOf(types),
                    List.copyOf(metrics), Map.copyOf(structures));
        }
    }

    private static final Set<Tree.Kind> BRANCHES = EnumSet.of(Tree.Kind.IF, Tree.Kind.FOR_LOOP,
            Tree.Kind.ENHANCED_FOR_LOOP, Tree.Kind.WHILE_LOOP, Tree.Kind.DO_WHILE_LOOP,
            Tree.Kind.CASE, Tree.Kind.CATCH, Tree.Kind.CONDITIONAL_EXPRESSION,
            Tree.Kind.CONDITIONAL_AND, Tree.Kind.CONDITIONAL_OR);
    private static final Set<Tree.Kind> STRUCTURES = EnumSet.of(Tree.Kind.CLASS, Tree.Kind.INTERFACE,
            Tree.Kind.ENUM, Tree.Kind.RECORD, Tree.Kind.METHOD, Tree.Kind.TRY,
            Tree.Kind.SWITCH, Tree.Kind.RETURN);
    private static final class Scan extends TreeScanner<Void, Void> {
        final CompilationUnitTree unit;
        final SourcePositions positions;
        final Source input;
        final List<Finding> findings;
        final List<Evidence> evidence;
        final List<Type> types;
        final List<Metric> metrics;
        final List<AnalysisRule> rules;
        final List<Tree.Kind> structure = new ArrayList<>();
        final Deque<Tree> ancestors = new ArrayDeque<>();
        final Deque<String> owners = new ArrayDeque<>();
        final Deque<Set<String>> stringScopes = new ArrayDeque<>();
        final Map<String, Set<String>> hierarchy;

        Scan(CompilationUnitTree unit, SourcePositions positions, Source input, List<Finding> findings,
             List<Evidence> evidence, List<Type> types, List<Metric> metrics, List<AnalysisRule> rules, Map<String, Set<String>> hierarchy) {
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

        long line(long offset) { return offset < 0 ? 1 : unit.getLineMap().getLineNumber(offset); }
        long line(Tree tree) { return line(positions.getStartPosition(unit, tree)); }
        long length(Tree tree) {
            long end = positions.getEndPosition(unit, tree);
            return end < 0 ? 1 : Math.max(1, line(Math.max(0, end - 1)) - line(tree) + 1);
        }
        void issue(Tree tree, String id, Severity severity, Category category, String message, String fix) {
            findings.add(new Finding(id, severity, category, input.name, line(tree), message, fix));
        }
        void evidence(Tree tree, String topic, Status status, String explanation) {
            long start = positions.getStartPosition(unit, tree);
            String snippet = start < 0 ? "" : input.code.substring((int) start,
                    snippetEnd(input.code, (int) start)).strip();
            evidence.add(new Evidence(topic, status, Objects.toString(owners.peek(), ""), input.name,
                    line(tree), snippet, explanation));
        }
        void hit(Tree tree, String topic, String explanation) {
            evidence(tree, topic, Status.DETECTED, explanation);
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
            var matcher = TODO.matcher(input.code);
            while (matcher.find()) if (matcher.group().startsWith("/") &&
                    (matcher.group().contains("TODO") || matcher.group().contains("FIXME"))) {
                findings.add(new Finding("TODO", Severity.INFO, Category.READABILITY, input.name,
                        line(matcher.start()), "Unresolved TODO or FIXME", "Resolve or track the work."));
            }
        }
    }

    private static void declarations(Tree tree, Scan scan) {
        if (tree instanceof ClassTree type) {
            inspectType(type, scan);
        } else if (tree instanceof MethodTree method && method.getBody() != null) {
            var counter = new TreeScanner<Void, Integer>() {
                int branches = 1;
                int nesting;
                @Override public Void scan(Tree node, Integer depth) {
                    if (node == null || node instanceof ClassTree) return null;
                    if (BRANCHES.contains(node.getKind())) {
                        branches++;
                        if (node instanceof StatementTree || node instanceof CatchTree) depth++;
                    }
                    nesting = Math.max(nesting, depth);
                    return super.scan(node, depth);
                }
            };
            counter.scan(method.getBody(), 0);
            long lines = scan.length(method);
            int parameters = method.getParameters().size();
            scan.metrics.add(new Metric(Objects.toString(scan.owners.peek(), ""), method.getName().toString(),
                    counter.branches, lines, parameters, counter.nesting));
            if (lines > 45) scan.issue(tree, "LONG_METHOD", Severity.MEDIUM, Category.MAINTAINABILITY,
                    "Method spans " + lines + " lines", "Extract focused methods.");
            if (counter.branches > 10) scan.issue(tree, "COMPLEXITY", Severity.MEDIUM, Category.MAINTAINABILITY,
                    "Cyclomatic complexity is " + counter.branches, "Reduce branching.");
            if (counter.nesting > 3) scan.issue(tree, "NESTING", Severity.MEDIUM, Category.MAINTAINABILITY,
                    "Control-flow nesting is " + counter.nesting, "Use guard clauses or extract methods.");
            if (parameters > 5) scan.issue(tree, "PARAMETERS", Severity.LOW, Category.MAINTAINABILITY,
                    "Method has " + parameters + " parameters", "Group related parameters.");
            if (method.getBody().getStatements().isEmpty() && method.getReturnType() != null)
                scan.issue(tree, "EMPTY_METHOD", Severity.LOW, Category.MAINTAINABILITY,
                        "Method body is empty", "Implement or document this method.");
            if (method.getReturnType() != null && !method.getName().toString().matches("[a-z][$a-zA-Z0-9]*"))
                scan.issue(tree, "METHOD_NAME", Severity.LOW, Category.READABILITY,
                        "Method name departs from lower camel case", "Use lower camel case.");
            if (method.getModifiers().getFlags().contains(javax.lang.model.element.Modifier.SYNCHRONIZED))
                scan.hit(tree, "Synchronization", "Synchronized method");
        } else if (tree instanceof VariableTree variable && variable.getType() != null) {
            String type = variable.getType().toString();
            if (type.equals("String") || type.equals("java.lang.String")) scan.stringScopes.peek().add(variable.getName().toString());
            if (scan.ancestors.peek() instanceof ClassTree) {
                var flags = variable.getModifiers().getFlags();
                if (flags.contains(javax.lang.model.element.Modifier.PRIVATE))
                    scan.hit(tree, "Encapsulation", "Private field");
                if (flags.contains(javax.lang.model.element.Modifier.PUBLIC)
                        && !flags.contains(javax.lang.model.element.Modifier.FINAL))
                    scan.issue(tree, "PUBLIC_FIELD", Severity.MEDIUM, Category.OOP,
                            "Public mutable field", "Use a private field and controlled access.");
            }
            if (variable.getInitializer() instanceof NewClassTree creation
                    && !rawType(creation.getIdentifier().toString()).equals(rawType(type))
                    && (isSupertype(rawType(creation.getIdentifier().toString()), rawType(type), scan.hierarchy, new HashSet<>())
                    || type.matches("(?:.*\\.)?(?:List|Set|Map|Collection|Iterable|Runnable|CharSequence)(?:<.*>)?")))
                scan.hit(tree, "Polymorphism", "Abstraction-typed reference holds a concrete implementation");
            else if (variable.getInitializer() instanceof NewClassTree creation
                    && !type.equals(creation.getIdentifier().toString()) && !type.equals("var"))
                scan.evidence(tree, "Polymorphism", Status.NEEDS_MANUAL_REVIEW,
                        "Review the declared reference type and assigned implementation");
        }
    }

    private static String rawType(String type) {
        int generic = type.indexOf('<');
        String base = generic < 0 ? type : type.substring(0, generic);
        return base.substring(base.lastIndexOf('.') + 1);
    }

    private static boolean isSupertype(String type, String target, Map<String, Set<String>> hierarchy, Set<String> seen) {
        if (!seen.add(type)) return false;
        return hierarchy.getOrDefault(type, Set.of()).stream()
                .anyMatch(parent -> parent.equals(target) || isSupertype(parent, target, hierarchy, seen));
    }

    private static void inspectType(ClassTree tree, Scan scan) {
        String name = tree.getSimpleName().toString();
        var parents = new LinkedHashSet<String>();
        var dependencies = new LinkedHashSet<String>();
        var members = new ArrayList<String>();
        if (tree.getExtendsClause() != null) {
            String parent = tree.getExtendsClause().toString();
            parents.add(parent);
            scan.hit(tree, "Inheritance", "Extends " + parent);
            if (parent.endsWith("Exception")) scan.hit(tree, "Custom Exception", "Extends " + parent);
        }
        for (Tree type : tree.getImplementsClause()) parents.add(type.toString());
        boolean abstraction = tree.getKind() == Tree.Kind.INTERFACE
                || tree.getModifiers().getFlags().contains(javax.lang.model.element.Modifier.ABSTRACT);
        if (abstraction) {
            scan.hit(tree, "Abstraction", "Declares a type abstraction");
            scan.hit(tree, tree.getKind() == Tree.Kind.INTERFACE ? "Interface" : "Abstract Class",
                    "Declares " + name);
        }
        for (Tree member : tree.getMembers()) {
            if (member instanceof VariableTree field && field.getType() != null) {
                members.add(visibility(field.getModifiers()) + field.getName() + " : " + field.getType());
                dependencies.add(field.getType().toString());
            } else if (member instanceof MethodTree method) {
                String params = String.join(", ", method.getParameters().stream()
                        .map(p -> p.getType().toString()).toList());
                members.add(visibility(method.getModifiers()) + (method.getReturnType() == null ? name
                        : method.getName()) + "(" + params + ")" + (method.getReturnType() == null ? ""
                        : " : " + method.getReturnType()));
                if (method.getReturnType() != null) dependencies.add(method.getReturnType().toString());
                method.getParameters().forEach(p -> dependencies.add(p.getType().toString()));
            }
        }
        if (!name.isEmpty()) {
            String pkg = scan.unit.getPackageName() == null ? "" : scan.unit.getPackageName() + ".";
            scan.types.add(new Type(pkg + name, abstraction && tree.getKind() == Tree.Kind.CLASS
                    ? "ABSTRACT CLASS" : tree.getKind().name(), scan.input.name, scan.line(tree),
                    List.copyOf(members), Set.copyOf(parents), Set.copyOf(dependencies)));
            if (!Character.isUpperCase(name.charAt(0)))
                scan.issue(tree, "CLASS_NAME", Severity.LOW, Category.READABILITY,
                        "Type name departs from upper camel case", "Use upper camel case.");
        }
        if (scan.length(tree) > 250) scan.issue(tree, "LARGE_CLASS", Severity.MEDIUM, Category.MAINTAINABILITY,
                "Type spans " + scan.length(tree) + " lines", "Split unrelated responsibilities.");
    }

    private static String visibility(ModifiersTree modifiers) {
        var flags = modifiers.getFlags();
        if (flags.contains(javax.lang.model.element.Modifier.PUBLIC)) return "+ ";
        if (flags.contains(javax.lang.model.element.Modifier.PRIVATE)) return "- ";
        if (flags.contains(javax.lang.model.element.Modifier.PROTECTED)) return "# ";
        return "~ ";
    }

    private static void reliability(Tree tree, Scan scan) {
        if (tree instanceof CatchTree block) {
            scan.hit(tree, "Exception Handling", "Catch handler");
            if (block.getBlock().getStatements().isEmpty())
                scan.issue(tree, "EMPTY_CATCH", Severity.HIGH, Category.RELIABILITY,
                        "Exceptions are silently discarded", "Handle, log, or propagate the exception.");
            if (Set.of("Exception", "Throwable", "java.lang.Exception", "java.lang.Throwable")
                    .contains(block.getParameter().getType().toString()))
                scan.issue(tree, "BROAD_CATCH", Severity.LOW, Category.RELIABILITY,
                        "Catch type is broad", "Catch specific exceptions where possible.");
        } else if (tree instanceof BinaryTree binary
                && (tree.getKind() == Tree.Kind.EQUAL_TO || tree.getKind() == Tree.Kind.NOT_EQUAL_TO)) {
            ExpressionTree left = binary.getLeftOperand(), right = binary.getRightOperand();
            if (left.getKind() != Tree.Kind.NULL_LITERAL && right.getKind() != Tree.Kind.NULL_LITERAL
                    && (left.getKind() == Tree.Kind.STRING_LITERAL || right.getKind() == Tree.Kind.STRING_LITERAL
                    || scan.stringScopes.stream().anyMatch(scope -> scope.contains(left.toString())
                    || scope.contains(right.toString()))))
                scan.issue(tree, "STRING_IDENTITY", Severity.HIGH, Category.RELIABILITY,
                        "POTENTIAL ISSUE: String reference identity used for comparison",
                        "Use equals or Objects.equals for content comparison.");
        } else if (tree instanceof LiteralTree literal && literal.getValue() instanceof Number number
                && Math.abs(number.doubleValue()) > 1 && !(scan.ancestors.peek() instanceof VariableTree)) {
            scan.issue(tree, "MAGIC_NUMBER", Severity.LOW, Category.READABILITY,
                    "Inline numeric constant " + number, "Give significant constants descriptive names.");
        } else if (tree instanceof MethodInvocationTree call) {
            String method = call.getMethodSelect().toString();
            if (method.equals("Thread.sleep") && scan.ancestors.stream().anyMatch(parent ->
                    parent instanceof MethodTree m && m.getName().contentEquals("actionPerformed")
                    || parent instanceof MethodInvocationTree inv
                    && inv.getMethodSelect().toString().matches(".*(?:invokeLater|addActionListener)")))
                scan.issue(tree, "EDT_BLOCKING", Severity.HIGH, Category.RELIABILITY,
                        "POTENTIAL ISSUE: Blocking call in a Swing callback", "Use a worker or Swing timer.");
            if (call.getMethodSelect() instanceof MemberSelectTree receiver
                    && receiver.getExpression() instanceof ParenthesizedTree paren
                    && paren.getExpression() instanceof TypeCastTree cast
                    && cast.getExpression().getKind() == Tree.Kind.NULL_LITERAL)
                scan.issue(tree, "NULL_RECEIVER", Severity.HIGH, Category.RELIABILITY,
                        "POTENTIAL ISSUE: Method receiver is null", "Check or initialize the receiver.");
            if (method.matches("Files\\.(newInputStream|newOutputStream|lines|list|walk|newBufferedReader|newBufferedWriter)")
                    && scan.ancestors.stream().noneMatch(parent -> parent instanceof TryTree t && !t.getResources().isEmpty()))
                scan.issue(tree, "RESOURCE", Severity.MEDIUM, Category.RELIABILITY,
                        "POTENTIAL ISSUE: Resource may remain open", "Use try-with-resources or explicit cleanup.");
            if (method.matches(".*\\.(substring|split|replace|trim|strip|charAt|startsWith|endsWith|equalsIgnoreCase)"))
                scan.evidence(tree, "String Processing", Status.PARTIALLY_DETECTED, "String-like method call");
        } else if (tree instanceof WhileLoopTree loop && loop.getCondition().toString().equals("(true)")
                && loop.getStatement() instanceof BlockTree body && body.getStatements().isEmpty()) {
            scan.issue(tree, "INFINITE_LOOP", Severity.HIGH, Category.RELIABILITY,
                    "POTENTIAL ISSUE: Empty loop has a constant true condition", "Add a stopping condition.");
        }
        switch (tree.getKind()) {
            case ASSERT -> scan.hit(tree, "Assertions", "Java assert statement");
            case SYNCHRONIZED -> scan.hit(tree, "Synchronization", "Synchronized block");
            case PARAMETERIZED_TYPE, TYPE_PARAMETER -> scan.hit(tree, "Generics", "Generic type");
            case TRY, THROW -> scan.hit(tree, "Exception Handling", "Exception control flow");
            case IMPORT -> {
                String value = ((ImportTree) tree).getQualifiedIdentifier().toString();
                if (value.matches("java\\.util\\.(List|Set|Map|Collection|ArrayList|HashMap|HashSet|TreeMap|PriorityQueue)"))
                    scan.evidence(tree, "Collections", Status.PARTIALLY_DETECTED, value);
                if (value.startsWith("java.io.") || value.startsWith("java.nio.file."))
                    scan.evidence(tree, "File I/O", Status.PARTIALLY_DETECTED, value);
                if (value.startsWith("javax.swing."))
                    scan.evidence(tree, "Swing GUI", Status.PARTIALLY_DETECTED, value);
            }
            case NEW_CLASS -> {
                String type = ((NewClassTree) tree).getIdentifier().toString();
                if (type.matches(".*(?:ArrayList|HashMap|HashSet|TreeMap|LinkedHashMap|PriorityQueue)(?:<.*>)?"))
                    scan.hit(tree, "Collections", "Constructs a collection");
                if (type.matches(".*(?:JFrame|JPanel|JButton|JDialog|JLabel|JTextField)"))
                    scan.hit(tree, "Swing GUI", "Constructs a Swing component");
                if (type.matches("(?:.*\\.)?(?:Thread|SwingWorker)(?:<.*>)?"))
                    scan.hit(tree, "Multithreading", "Constructs a thread or Swing worker");
            }
            default -> { }
        }
        if (tree instanceof MethodInvocationTree call) {
            String method = call.getMethodSelect().toString();
            if (method.matches(".*\\.add\\w+Listener")) scan.hit(tree, "Event Handling", "Registers an event listener");
            if (method.matches(".*Executors\\.new\\w+")) scan.hit(tree, "Multithreading", "Creates an executor");
            if (method.matches(".*Files\\.(read\\w*|write\\w*|new\\w*|copy|list|walk)"))
                scan.hit(tree, "File I/O", "Uses Java Files API");
        }
    }
}
