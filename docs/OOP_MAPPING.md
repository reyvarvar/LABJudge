# PBO mapping

| Concept | Example |
| --- | --- |
| Encapsulation | Project snapshots defensively copy sources, test and rubric records validate values |
| Abstraction | CodeAnalyzer, AnalysisRule, SimilarityStrategy, OutputComparator, ReportExporter and ProgressListener |
| Inheritance | QualityAnalyzer, the token and structural similarity strategies, and the concrete report exporters extend abstract base types |
| Polymorphism | The analyzer iterates rule callbacks, reports use ReportExporter, and test cases select an OutputComparator |
| Collections | ArrayList for diagnostics, TreeMap for paths, HashSet for signatures, PriorityQueue for coupling |
| Exceptions | Import, parsing, compiler availability, execution deadlines, submissions, rubrics and report writes expose domain-specific errors |
| Assertions | Enable with `-ea` to verify internal invariants and run suite assertions |
| Threads and synchronization | Batch workers, SwingWorker, scheduled debouncing, synchronized history I/O |
| Swing and events | Event callbacks switch views, manage grading, and navigate source from diagrams and findings |
