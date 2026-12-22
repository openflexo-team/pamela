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
