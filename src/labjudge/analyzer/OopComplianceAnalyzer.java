package labjudge.analyzer;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import labjudge.model.EvidenceStatus;
import labjudge.model.JavaType;
import labjudge.model.QualityCategory;
import labjudge.model.Severity;

public final class OopComplianceAnalyzer implements AnalysisRule {
    public static final List<String> TOPICS = List.of("Encapsulation", "Abstraction", "Inheritance",
            "Polymorphism", "Interface", "Abstract Class", "String Processing", "Generics",
            "Collections", "Exception Handling", "Custom Exception", "Assertions", "File I/O",
            "Swing GUI", "Event Handling", "Multithreading", "Synchronization");

    @Override public void inspect(Tree tree, AstScan scan) {
        if (tree instanceof ClassTree type) {
            inspectType(type, scan);
        } else if (tree instanceof MethodTree method
                && method.getModifiers().getFlags().contains(javax.lang.model.element.Modifier.SYNCHRONIZED)) {
            scan.hit(tree, "Synchronization", "Synchronized method");
        } else if (tree instanceof VariableTree variable && variable.getType() != null) {
            String type = variable.getType().toString();
            if (type.equals("String") || type.equals("java.lang.String")) scan.declareString(variable.getName().toString());
            if (scan.parent() instanceof ClassTree) {
                var flags = variable.getModifiers().getFlags();
                if (flags.contains(javax.lang.model.element.Modifier.PRIVATE))
                    scan.hit(tree, "Encapsulation", "Private field");
                if (flags.contains(javax.lang.model.element.Modifier.PUBLIC)
                        && !flags.contains(javax.lang.model.element.Modifier.FINAL))
                    scan.issue(tree, "PUBLIC_FIELD", Severity.MEDIUM, QualityCategory.OOP,
                            "Public mutable field", "Use a private field and controlled access.");
            }
            if (variable.getInitializer() instanceof NewClassTree creation
                    && !AstScan.rawType(creation.getIdentifier().toString()).equals(AstScan.rawType(type))
                    && (isSupertype(AstScan.rawType(creation.getIdentifier().toString()), AstScan.rawType(type), scan, new HashSet<>())
                    || type.matches("(?:.*\\.)?(?:List|Set|Map|Collection|Iterable|Runnable|CharSequence)(?:<.*>)?")))
                scan.hit(tree, "Polymorphism", "Abstraction-typed reference holds a concrete implementation");
            else if (variable.getInitializer() instanceof NewClassTree creation
                    && !type.equals(creation.getIdentifier().toString()) && !type.equals("var"))
                scan.evidence(tree, "Polymorphism", EvidenceStatus.NEEDS_MANUAL_REVIEW,
                        "Review the declared reference type and assigned implementation");
        }
        switch (tree.getKind()) {
            case ASSERT -> scan.hit(tree, "Assertions", "Java assert statement");
            case SYNCHRONIZED -> scan.hit(tree, "Synchronization", "Synchronized block");
            case PARAMETERIZED_TYPE, TYPE_PARAMETER -> scan.hit(tree, "Generics", "Generic type");
            case TRY, THROW -> scan.hit(tree, "Exception Handling", "Exception control flow");
            case IMPORT -> {
                String value = ((ImportTree) tree).getQualifiedIdentifier().toString();
                if (value.matches("java\\.util\\.(List|Set|Map|Collection|ArrayList|HashMap|HashSet|TreeMap|PriorityQueue)"))
                    scan.evidence(tree, "Collections", EvidenceStatus.PARTIALLY_DETECTED, value);
                if (value.startsWith("java.io.") || value.startsWith("java.nio.file."))
                    scan.evidence(tree, "File I/O", EvidenceStatus.PARTIALLY_DETECTED, value);
                if (value.startsWith("javax.swing."))
                    scan.evidence(tree, "Swing GUI", EvidenceStatus.PARTIALLY_DETECTED, value);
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

    private static boolean isSupertype(String type, String target, AstScan scan, Set<String> seen) {
        if (!seen.add(type)) return false;
        return scan.parentsOf(type).stream()
                .anyMatch(parent -> parent.equals(target) || isSupertype(parent, target, scan, seen));
    }

    private static void inspectType(ClassTree tree, AstScan scan) {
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
            String pkg = scan.packageName().isEmpty() ? "" : scan.packageName() + ".";
            scan.addType(new JavaType(pkg + name, abstraction && tree.getKind() == Tree.Kind.CLASS
                    ? "ABSTRACT CLASS" : tree.getKind().name(), scan.file(), scan.line(tree),
                    List.copyOf(members), Set.copyOf(parents), Set.copyOf(dependencies)));
            if (!Character.isUpperCase(name.charAt(0)))
                scan.issue(tree, "CLASS_NAME", Severity.LOW, QualityCategory.READABILITY,
                        "Type name departs from upper camel case", "Use upper camel case.");
        }
        if (scan.length(tree) > 250) scan.issue(tree, "LARGE_CLASS", Severity.MEDIUM, QualityCategory.MAINTAINABILITY,
                "Type spans " + scan.length(tree) + " lines", "Split unrelated responsibilities.");
    }

    private static String visibility(ModifiersTree modifiers) {
        var flags = modifiers.getFlags();
        if (flags.contains(javax.lang.model.element.Modifier.PUBLIC)) return "+ ";
        if (flags.contains(javax.lang.model.element.Modifier.PRIVATE)) return "- ";
        if (flags.contains(javax.lang.model.element.Modifier.PROTECTED)) return "# ";
        return "~ ";
    }
}
