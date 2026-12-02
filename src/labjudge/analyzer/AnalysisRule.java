package labjudge.analyzer;

import com.sun.source.tree.Tree;

public interface AnalysisRule { void inspect(Tree node, AstScan scan); }
