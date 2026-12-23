# pamela — Known defects

Bugs of the modeling framework (pamela-core) that are known and not fixed yet. Each entry says what is verified, how to reproduce it, and how to work around it. Features and evolutions go to `BACKLOG.md`, not here.

Identifiers are stable and never reused: `PAMELA-D-<n>`. Reference them from commits and from other entries.

Status legend: `TODO` · `IN PROGRESS` · `BLOCKED` · `DONE` · `DEFERRED`.

Fixed defects are moved to [`FIXED_DEFECTS.md`](./FIXED_DEFECTS.md) once their status is `DONE`.

---

### PAMELA-D-1 — "already recording" is logged by the undo manager when an action runs inside another  ·  `TODO`

**GitHub:** [openflexo-team/pamela#6](https://github.com/openflexo-team/pamela/issues/6)

**Symptom.** `[PLEASE TRACK ME] : UndoManager exception: already recording <Unidentified recording> | <name of an action>` (`UndoManager.startRecording`), 3 times when a Formose project is opened and many more while it is used (creating an element, instantiating a methodology, dropping a shape), always with the name of the action that was recording (`Create element`, `Gives formose nature`, `CreateFunctionalGoal`…).

**Read.** The message is the authors' own marker (`[PLEASE TRACK ME]`) in `UndoManager.startRecording`: a second edition starts while one is recording, as when an action runs an embedded action. Whether the second edition is lost or merged, and whether undo then undoes the right thing, was not examined.

### PAMELA-D-12 — `ValidationReport.delete()` leaves its validation nodes listening to the validated objects  ·  `TODO`

**GitHub:** [openflexo-team/pamela#22](https://github.com/openflexo-team/pamela/issues/22)

**Symptom (found 2026-12-18, review of PAMELA-D-10).** Deleting a `ValidationReport` deletes its issues and clears its root node, but no
`ValidationNode` is deleted: each node keeps the property-change listener it put on its object at creation. Code that drops a report and
keeps the model (a cache of reports per object, a report replaced by a new one) leaves one listener per validated object, and the report
stays reachable from the model.

**Verified.** By reading `ValidationReport.delete()` (issues deleted, then `rootNode.clear()`, which only clears issues) and
`ValidationNode` (listener added in its constructor, removed only by `ValidationNode.delete()`). Not measured on a caller: the FML language
server is not concerned, it deletes the root node of a report when its document is closed (`FMLDocumentAnalyzer`); the reports kept by the
controllers of the application were not examined.

**How to reproduce.** Validate an object, call `delete()` on the report: the object keeps the listener of its node.

**Lead.** `ValidationReport.delete()` deletes the root node (which deletes its children and their issues).

### PAMELA-D-13 — An object moved to another parent during a revalidation has no validation node until the next revalidation  ·  `TODO`

**GitHub:** [openflexo-team/pamela#23](https://github.com/openflexo-team/pamela/issues/23)

**Symptom (found 2026-12-18, review of PAMELA-D-10).** When a revalidation meets an object that moved from one parent to another, the new
parent finds the node of the object still in the index of the report and does not create one; the old parent then drops that node. The object
is left without node, so its issues are missing from the report until the next revalidation.

**Verified.** By reading `ValidationNode._updateChildren`: a child is created only when `getValidationNode(object)` is null, and a child no
longer embedded is removed from its parent and from the index. Since PAMELA-D-10 a dropped node is also deleted. Not reproduced by a test.

**How to reproduce (to be written).** Validate a tree, move a child to another parent, revalidate the root: the moved child has no node and
no issue in the report.

**Lead.** Adopt the existing node in the new parent (re-parent it) instead of creating a new one, or create the node of the new parent when
the indexed one belongs to another parent.

### PAMELA-D-14 — Updating an object from another version of itself may overflow the stack  ·  `TODO`

**GitHub:** [openflexo-team/pamela#26](https://github.com/openflexo-team/pamela/issues/26)

**Symptom (found 2026-12-22, FML language server).** Opening `Formose.fml` (formod) gives no diagnostic: `updateWith` ends on a
`StackOverflowError`, whose stack repeats `CompareAndMergeUtils.getDistance` → `getDistanceBetweenListValues` → `match` →
`bruteForceMatch` → `getBestMatch` → `getDistanceBetweenValues`. The error was lost silently until CORE-F-45, which reports it in the document.

**Verified.** Reproduced on the server without technology adapter, before and after CORE-F-45. Not tried with the adapters this unit uses
(REST, docx), whose absence leaves many unresolved objects, nor in the integrated editor, which uses the same update.

**How to reproduce.** Start `fml-lsp` on a folder holding `formod/formod-rc`, open `Formose.fml/Formose.fml`.

**Lead.** The distance follows the references of the objects from one to the next. Not examined: whether `visitedObjects` lets a cycle
through, or the graph is only deep.

### PAMELA-D-15 — Updating an object fails on a value that the model factory does not know  ·  `TODO`

**GitHub:** [openflexo-team/pamela#27](https://github.com/openflexo-team/pamela/issues/27)

**Symptom (found 2026-12-23, FML language server).** Opening `Mapping.fml` (city-mapping) or the `DiagramSpecification.fml` units of
integration-tests-rc gives "Internal error of the FML language server". `updateWith` ends on a `NullPointerException` at
`CompareAndMergeUtils.getDistance` (line 590): `source` is null.

**Verified.** Reproduced with the adapters these units use (diagram, EMF, OWL) on the classpath, opened during the load of the workspace or
after it. `BPMNModel.fml` and `ProcessDiagram.fml` (bpmn-modeler) fail too, their stack was not read. Not tried in the integrated editor,
which uses the same update.

**Lead.** `getDistanceBetweenValues` asks the factory for the handler of the value; it is null for an object of another factory. The test
made for the opposite object (`oppositeObjectHandler == null` gives a distance of 1) is missing for the source.
