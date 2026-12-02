# Architecture

| Component | Responsibility |
| --- | --- |
| `model`, `exception` | Project snapshots, sources, result records, and domain errors |
| `analyzer` | AST parsing, quality rules, complexity metrics, OOP evidence, and dependency summaries |
| `similarity` | Exact source digests and independent token and structure strategies |
| `grader` | Compilation, approved console execution, output comparison, and parallel batch grading |
| `monitor` | Debounced file watching and local analysis history |
| `report` | CSV, text, self-contained HTML, and PNG exports |
| `ui.panels` | Feature controls and presentation, coordinated by the workspace session |
| `ui.theme`, `ui.charts` | Swing component styling and Graphics2D visualizations |
| `ui.MainFrame`, `Main` | Navigation, window layout, and the application entry point |

The event dispatch thread updates Swing components. SwingWorker runs project analysis, grading, similarity, and text report writes. Batch jobs use up to four workers, and the grader consumes child process input and output concurrently. Window close stops monitoring and cancels active work.

ZIP input is read directly from entries, with normalized path validation, a source budget and an entry count limit. Compiled class files use a fresh temporary directory for each grading operation. Approved subprocess execution uses time and output limits and a bounded JVM heap. Subprocesses run with the account's operating system permissions.
