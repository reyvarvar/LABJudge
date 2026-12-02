package labjudge.analyzer;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.CatchTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TryTree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.WhileLoopTree;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import labjudge.model.AnalysisResult;
import labjudge.model.EvidenceStatus;
import labjudge.model.Project;
import labjudge.model.QualityCategory;
import labjudge.model.Severity;

public final class QualityAnalyzer extends AbstractCodeAnalyzer implements AnalysisRule {
    private final AstParser parser = new AstParser();

    public QualityAnalyzer() {
        super(List.of(new ComplexityAnalyzer(), new OopComplianceAnalyzer()));
    }

    @Override public AnalysisResult analyze(Project project) throws IOException {
        var rules = new ArrayList<>(rules());
        rules.add(this);
        return parser.parse(project, rules);
    }

    @Override public void inspect(Tree tree, AstScan scan) {
        if (tree instanceof CatchTree block) {
            scan.hit(tree, "Exception Handling", "Catch handler");
            if (block.getBlock().getStatements().isEmpty())
                scan.issue(tree, "EMPTY_CATCH", Severity.HIGH, QualityCategory.RELIABILITY,
                        "Exceptions are silently discarded", "Handle, log, or propagate the exception.");
            if (Set.of("Exception", "Throwable", "java.lang.Exception", "java.lang.Throwable")
                    .contains(block.getParameter().getType().toString()))
                scan.issue(tree, "BROAD_CATCH", Severity.LOW, QualityCategory.RELIABILITY,
                        "Catch type is broad", "Catch specific exceptions where possible.");
        } else if (tree instanceof BinaryTree binary
                && (tree.getKind() == Tree.Kind.EQUAL_TO || tree.getKind() == Tree.Kind.NOT_EQUAL_TO)) {
            ExpressionTree left = binary.getLeftOperand(), right = binary.getRightOperand();
            if (left.getKind() != Tree.Kind.NULL_LITERAL && right.getKind() != Tree.Kind.NULL_LITERAL
                    && (left.getKind() == Tree.Kind.STRING_LITERAL || right.getKind() == Tree.Kind.STRING_LITERAL
                    || scan.isString(left.toString()) || scan.isString(right.toString())))
                scan.issue(tree, "STRING_IDENTITY", Severity.HIGH, QualityCategory.RELIABILITY,
                        "POTENTIAL ISSUE: String reference identity used for comparison",
                        "Use equals or Objects.equals for content comparison.");
        } else if (tree instanceof LiteralTree literal && literal.getValue() instanceof Number number
                && Math.abs(number.doubleValue()) > 1 && !(scan.parent() instanceof VariableTree)) {
            scan.issue(tree, "MAGIC_NUMBER", Severity.LOW, QualityCategory.READABILITY,
                    "Inline numeric constant " + number, "Give significant constants descriptive names.");
        } else if (tree instanceof MethodInvocationTree call) {
            String method = call.getMethodSelect().toString();
            if (method.equals("Thread.sleep") && scan.ancestors().anyMatch(parent ->
                    parent instanceof MethodTree m && m.getName().contentEquals("actionPerformed")
                    || parent instanceof MethodInvocationTree inv
                    && inv.getMethodSelect().toString().matches(".*(?:invokeLater|addActionListener)")))
                scan.issue(tree, "EDT_BLOCKING", Severity.HIGH, QualityCategory.RELIABILITY,
                        "POTENTIAL ISSUE: Blocking call in a Swing callback", "Use a worker or Swing timer.");
            if (call.getMethodSelect() instanceof MemberSelectTree receiver
                    && receiver.getExpression() instanceof ParenthesizedTree paren
                    && paren.getExpression() instanceof TypeCastTree cast
                    && cast.getExpression().getKind() == Tree.Kind.NULL_LITERAL)
                scan.issue(tree, "NULL_RECEIVER", Severity.HIGH, QualityCategory.RELIABILITY,
                        "POTENTIAL ISSUE: Method receiver is null", "Check or initialize the receiver.");
            if (method.matches("Files\\.(newInputStream|newOutputStream|lines|list|walk|newBufferedReader|newBufferedWriter)")
                    && scan.ancestors().noneMatch(parent -> parent instanceof TryTree t && !t.getResources().isEmpty()))
                scan.issue(tree, "RESOURCE", Severity.MEDIUM, QualityCategory.RELIABILITY,
                        "POTENTIAL ISSUE: Resource may remain open", "Use try-with-resources or explicit cleanup.");
            if (method.matches(".*\\.(substring|split|replace|trim|strip|charAt|startsWith|endsWith|equalsIgnoreCase)"))
                scan.evidence(tree, "String Processing", EvidenceStatus.PARTIALLY_DETECTED, "String-like method call");
        } else if (tree instanceof WhileLoopTree loop && loop.getCondition().toString().equals("(true)")
                && loop.getStatement() instanceof BlockTree body && body.getStatements().isEmpty()) {
            scan.issue(tree, "INFINITE_LOOP", Severity.HIGH, QualityCategory.RELIABILITY,
                    "POTENTIAL ISSUE: Empty loop has a constant true condition", "Add a stopping condition.");
        }
    }
}
