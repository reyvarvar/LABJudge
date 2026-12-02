# Architecture

| Component | Responsibility |
| --- | --- |
| Project | Reads bounded Java source snapshots from files, directories, and ZIP entries |
| Analysis | Parses Java, dispatches analysis rules, computes findings, metrics, evidence and score |
| Similarity | Compares Java source digests and normalized token and AST sequences |
| Grader | Compiles in temporary directories and runs approved console test cases in isolated JVM processes |
| Batch | Runs the same analysis and grader in a bounded worker pool and applies rubric weights |
| Monitor | Registers project directories with WatchService and debounces updates |
| Reports | Renders CSV, text and self-contained HTML and stores analysis history |
| Visuals | Draws the score chart, match heatmap and interactive UML canvas |
| LabJudge | Owns the Swing views, session state and background work |

The event dispatch thread updates Swing components. SwingWorker runs project analysis, grading, similarity, and text report writes. Batch jobs use up to four workers, and the grader consumes child process input and output concurrently. Window close stops monitoring and cancels active work.

ZIP input is read directly from entries, with normalized path validation, a source budget and an entry count limit. Compiled class files use a fresh temporary directory for each grading operation. Approved subprocess execution uses time and output limits and a bounded JVM heap. Subprocesses run with the account's operating system permissions.
