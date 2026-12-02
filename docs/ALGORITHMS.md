# Algorithms

## Java analysis and quality

JavacTask parses source in memory. Tree scanners process the available tree even when parsing produces diagnostics. Complexity starts at one and increments for branch and short-circuit nodes. Rules carry severity, category, location and a recommendation. Categories start at 100 and lose points for findings, with a floor at zero. The compiler supplies the correctness score when available. The total is a weighted mean over evaluated categories.

OOP evidence comes from declarations, initializers, and API usage patterns. For example, a reference declared with a superclass and initialized with a known subtype gives evidence of polymorphism. Ambiguous references and findings such as potential resource leaks require manual review.

## Similarity

An exact SHA-256 digest is computed over the source text encoded as UTF-8. Identifier-normalized token 5-grams and AST 4-grams are compared by Jaccard similarity, the size of the intersection divided by the size of the union. Starter source excludes exact template copies and removes its grams from other files. The interface marks pairs that clear the selected threshold for review.

## Grading and dependency analysis

The grader compares stdout using exact, per-line trailing whitespace, or normalized whitespace rules. Functional correctness is the accepted test weight divided by the total weight. Batch grading applies rubric weights to evaluated components. UML dependencies derive from declarations and method or field types. A depth-first traversal identifies dependency back edges, and outgoing edge counts rank coupling.
