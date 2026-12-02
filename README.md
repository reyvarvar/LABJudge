# LabJudge Pro

LabJudge Pro is an offline Java desktop tool for auditing and grading Java source projects. It uses Swing and the public Javac Compiler Tree API. The only application prerequisite is a full JDK 17 or newer. To open the Swing window you also need a graphical session.

## Open the GUI

In VS Code, open `LABJudge.code-workspace` with the Extension Pack for Java installed. Open `src/labjudge/Main.java` and click **Run Java** above `main`, or press **F5** with **LabJudge Pro (GUI)** selected.

From a terminal in the repository folder, use the same JDK commands on Windows, Linux, or macOS.

```text
javac --release 17 -encoding UTF-8 -d out/classes -sourcepath src src/labjudge/Main.java
java -cp out/classes labjudge.Main
```

To open a project at startup, append its path to the second command.

## Run the engine tests

```text
javac --release 17 -encoding UTF-8 -d out/classes -sourcepath src tests/EngineTests.java
java -ea -Djava.awt.headless=true -cp out/classes labjudge.EngineTests
```

## Using the app

- **Student** can review findings, PBO evidence, file similarity, console tests, UML, and changes over time.
- **Lecturer / Assistant** can apply one rubric and one test suite to multiple submissions, review similarity, edit overrides and notes, and export grades.
- **Compile** evaluates compilation without running submitted code. **Run tests** asks for confirmation. Use trusted source for execution because the child JVM has the local account's permissions.
- Similarity scores surface pairs for human review. The rubric uses functional correctness, code quality, OOP evidence, and reliability.

The app reads Java files, directories, and ZIP files. It stores analysis history in `~/.labjudge/history.tsv`. Test cases, rubric adjustments, starter exclusions, and batch review edits belong to the open session. Export reviewed grades before closing it.

See the [demo guide](docs/DEMO_GUIDE.md), [architecture](docs/ARCHITECTURE.md), [OOP mapping](docs/OOP_MAPPING.md), and [algorithms](docs/ALGORITHMS.md).
