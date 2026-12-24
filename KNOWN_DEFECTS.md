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

### PAMELA-D-16 — `updateWith` updates the object a reference points to, instead of changing the reference  ·  `TODO`

**Symptom (found 2026-12-23, review of PAMELA-D-14).** When a single property refers to one object in the edited version and to another one in
the new version, `updateWith` updates the first object with the second one, as if it were contained, instead of making the property refer to
the other object. The first object may then be overwritten while it is still used elsewhere, or the change of reference be lost. When the
references form cycles of different lengths, the update never ends (`StackOverflowError`).

**Verified.** By probes of the review, before and after PAMELA-D-14: `a.next = a` updated with `p.next = q, q.next = p` overflows the stack; on
1 500 random graphs of 2 to 5 objects with one edit, 55 overflow. Since PAMELA-D-14 the lists may be matched in another order, so which wrong
result comes out may differ. Not seen on FML units: 362 random edits (references redirected, lines deleted), each one merged then undone, on 10
units of formod, mom-challenge, the UML modeler and json-ta gave the same concepts, parents, properties, types and behaviours as a new parse.

**How to reproduce.** Two `Resource` of `updatewith5` (pamela-core tests): a ring of one updated with a ring of two.

**Lead.** Tell a reference from a contained object (`@Embedded`, `@CloningStrategy`), and change the reference: `updateReferences` already
replaces the objects of the new version by those they are mapped to. The pairs being updated must also be kept, as for the distance.

### PAMELA-D-17 — An object added at the head of a list by `updateWith` may be placed second  ·  `TODO`

**Symptom (found 2026-12-23, analysis of PAMELA-D-14).** A property added before the others in the text of an FML unit may be second in the list
of the updated model: the order of the model is then not the one of the text.

**Verified.** On `City1/View.fml` and `Mapping.fml` (city-mapping), adding a property at the head of the model: the list is `[model1,
probeProperty, model2]` or `[probeProperty, model1, model2]` according to the order in which the other objects were matched.

**How to reproduce.** Merge a text with one more property at the head of a model that has two, and read the list of properties.

**Lead (by reading).** The final reindexing of `updateWith` compares the wanted index with the list as it was before the additions, and skips
the objects that were not in it: the added objects are never moved to their index.
