# Demonstration

1. Compile the app as described in the README, then run `java -cp out/classes labjudge.Main samples/A`. Inspect PBO evidence, the source tree and the UML diagram.
2. Open `samples/B`. Go to Code Quality and open a finding to jump to its source line.
3. Open `samples/C`. Use Similarity → Compare project, then open a pair to compare the two sources.
4. Open `samples/D/accepted`. Set main class to `Main` and add a test with stdin `5`, expected stdout `10`, a 2000 ms timeout and Normalized Whitespace. Compile, then run the trusted test.
5. Switch to Lecturer / Assistant. Select the five subfolders under `samples/D` as submissions and grade them with the same test. Review the grades, edit an override or note, and export the CSV.
6. Copy a sample folder to an editable location, open the copy, and start Live Monitor. Edit a source file and compare the resulting History entries.
7. For self-analysis, open this repository's `src` directory or run the test suites.
