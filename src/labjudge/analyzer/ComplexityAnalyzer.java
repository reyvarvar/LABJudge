package labjudge.analyzer;

import com.sun.source.tree.CatchTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;
import labjudge.model.MethodMetric;
import labjudge.model.QualityCategory;
import labjudge.model.Severity;

public final class ComplexityAnalyzer implements AnalysisRule {
    @Override public void inspect(Tree tree, AstScan scan) {
        if (tree instanceof MethodTree method && method.getBody() != null) {
            var counter = new TreeScanner<Void, Integer>() {
                int branches = 1;
                int nesting;
                @Override public Void scan(Tree node, Integer depth) {
                    if (node == null || node instanceof ClassTree) return null;
                    if (AstScan.BRANCHES.contains(node.getKind())) {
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
            scan.addMetric(new MethodMetric(scan.owner(), method.getName().toString(),
                    counter.branches, lines, parameters, counter.nesting));
            if (lines > 45) scan.issue(tree, "LONG_METHOD", Severity.MEDIUM, QualityCategory.MAINTAINABILITY,
                    "Method spans " + lines + " lines", "Extract focused methods.");
            if (counter.branches > 10) scan.issue(tree, "COMPLEXITY", Severity.MEDIUM, QualityCategory.MAINTAINABILITY,
                    "Cyclomatic complexity is " + counter.branches, "Reduce branching.");
            if (counter.nesting > 3) scan.issue(tree, "NESTING", Severity.MEDIUM, QualityCategory.MAINTAINABILITY,
                    "Control-flow nesting is " + counter.nesting, "Use guard clauses or extract methods.");
            if (parameters > 5) scan.issue(tree, "PARAMETERS", Severity.LOW, QualityCategory.MAINTAINABILITY,
                    "Method has " + parameters + " parameters", "Group related parameters.");
            if (method.getBody().getStatements().isEmpty() && method.getReturnType() != null)
                scan.issue(tree, "EMPTY_METHOD", Severity.LOW, QualityCategory.MAINTAINABILITY,
                        "Method body is empty", "Implement or document this method.");
            if (method.getReturnType() != null && !method.getName().toString().matches("[a-z][$a-zA-Z0-9]*"))
                scan.issue(tree, "METHOD_NAME", Severity.LOW, QualityCategory.READABILITY,
                        "Method name departs from lower camel case", "Use lower camel case.");
        }
    }
}
