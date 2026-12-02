# LabJudge Pro

LabJudge Pro is an offline Java desktop tool for auditing and grading Java source projects. It uses Swing and the public Javac Compiler Tree API. The only application prerequisite is a full JDK 17 or newer. To open the Swing window you also need a graphical session.

| Task | Linux / macOS | Windows |
| --- | --- | --- |
| Build | `./build.sh` | `build.bat` |
| Run | `./run.sh` | `run.bat` |
| Run the test suites | `./test.sh` | `test.bat` |

Set `JAVA_HOME` if your full JDK is outside your PATH. To open a project at startup, pass its path as the first argument to the run script.

- **Student** can review findings, PBO evidence, file similarity, console tests, UML, and changes over time.
- **Lecturer / Assistant** can apply one rubric and one test suite to multiple submissions, review similarity, edit overrides and notes, and export grades.
- **Compile** evaluates compilation without running submitted code. **Run tests** asks for confirmation. Use trusted source for execution because the child JVM has the local account's permissions.
- Similarity scores surface pairs for human review. The rubric uses functional correctness, code quality, OOP evidence, and reliability.

The app reads Java files, directories, and ZIP files. It stores analysis history in `~/.labjudge/history.tsv`. Test cases, rubric adjustments, starter exclusions, and batch review edits belong to the open session. Export reviewed grades before closing it.

See the [demo guide](docs/DEMO_GUIDE.md), [architecture](docs/ARCHITECTURE.md), [OOP mapping](docs/OOP_MAPPING.md), and [algorithms](docs/ALGORITHMS.md).
