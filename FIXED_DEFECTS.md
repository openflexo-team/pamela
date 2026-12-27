# pamela — Fixed defects

Defects of pamela that are fixed: entries moved from [`KNOWN_DEFECTS.md`](./KNOWN_DEFECTS.md) once their status is `DONE`,
with what was verified, the cause and the fix. Identifiers are those of `KNOWN_DEFECTS.md`, never reused.

---

### PAMELA-D-2 — "Could not compute distance from a File for a non-file resource" is logged for a resource the converter addresses correctly  ·  `DONE`

**GitHub:** [openflexo-team/pamela#7](https://github.com/openflexo-team/pamela/issues/7)

**Symptom.** 62 warnings at the start of formod-app, on the AWT thread: `Could not compute distance from a File for a non-file resource: …formod-rc-2.99-SNAPSHOT.jar!/DomainModel/Icons/Variable.png` (38) and `Enumeration.png` (24). Every one comes from `RelativePathResourceConverter.computeRelativePath`, the only caller of `Resource.distance`.

**Verified.** A diagram has two container resources: its own directory, on disk (set by `DiagramFactory`), and the one of its diagram specification, in a jar (`DiagramResourceImpl.setMetaModelResource`). To serialize a resource of that jar the converter asks both for a distance and keeps the nearest. The one on disk cannot measure a resource of a jar: `FileResourceImpl.distance` warns and answers 1000, so the container of the jar was chosen, rightly. Only the warning was wrong (and the symmetrical `JarResourceImpl` / `InJarResourceImpl` one).

**Fixed (2026-10-13).** The converter no longer asks a container of the file system for the distance to a resource of a jar, nor the other way round: that distance is `Integer.MAX_VALUE`. `TestRelativePathResourceConverter.testContainersOfDifferentKinds` fails without the fix. Confirmed on a formod-app start with a Formose project opened and a domain diagram displayed (2026-10-13): 62 -> 0 `Could not compute distance` (the same project load, 32 `TestsFlexo` lines in the log, gave 62 before the fix). The start measured just before did not open any project, hence no conversion at all.

### PAMELA-D-3 — The synthetic `<Impl>_<Iface>_Proxy` class replaces the declared implementing class  ·  `DONE`

**GitHub:** [openflexo-team/pamela#8](https://github.com/openflexo-team/pamela/issues/8)

**Symptom.** When an entity's implementing class is not in the package of its interface, `getImplementingClassForInterface`, `ProxyMethodHandler.getSuperClass()` and `getOverridingSuperClass()` answer a generated class `<ifacePkg>.<Impl>_<Iface>_Proxy` instead of the declared one, as soon as one instance was created.

**Verified.** The Java 11 work-around of `PAMELAProxyFactory.newInstance` (PAMELA-30, 2020) inserts that empty subclass, defined in the interface's package, as the super class of the javassist proxy, through `setProxySuperClass`, which overwrites the super class the factory reports. `ImplementingClassTest.testImplementingClassInAnotherPackage` (interface `implementingclass.Item`, implementation `implementingclass.impl.ItemImpl` set by `setImplementingClassForInterface`) fails: expected `ItemImpl`, got `ItemImpl_Item_Proxy`.

**Consequences.** `XMLSerializer` writes `getOverridingSuperClass().getName()` as the `p:class` attribute, so an entity serialized with its model entity name (an entity not known to the factory's context) and an overridden implementation would carry the synthetic name, which does not exist in a fresh JVM. Not reproduced through serialization. Disappears with the Byte Buddy backend (PAMELA-F-1), which needs no intermediate class.

**Fixed (2026-10-16).** `PAMELAProxyFactory` no longer extends javassist's `ProxyFactory`: it keeps the declared implementing class itself and gives the intermediate class only to the javassist factory it holds, once per factory instead of at each instantiation. The generation of the intermediate class is now synchronized. `ImplementingClassTest` passes; pamela-core 75/75.

Since 2026-10-18 the intermediate class itself is gone with javassist (PAMELA-F-1): the proxy extends the declared implementing class directly.

### PAMELA-D-4 — With javassist, an implementation class loaded by a child class loader is replaced by another copy  ·  `DONE`

**GitHub:** [openflexo-team/pamela#9](https://github.com/openflexo-team/pamela/issues/9)

**Symptom.** An entity whose implementation class is loaded by a child class loader (child-first, as the jar class loader of a technology adapter), in another package than its interface, gets a proxy that does not extend that implementation class but another copy of it, loaded by the loader of the interface.

**Verified.** `ProxyBackendTest.testImplementationInAChildClassLoader[javassist]` (2026-10-18): `ChildItemImpl`, defined by a `ChildFirstLoader`, implementing `Item` of the parent loader. The intermediate class of the PAMELA-30 work-around is built from the name of the implementation class, resolved by `ClassPool.getDefault()` on the system class path, and defined next to the interface: its super class is whatever class of that name the interface's loader finds. When none is found, `NotFoundException` is printed and the intermediate class extends `Object`. Not observed in an application.

**Fix.** None for the javassist backend, which is to be removed (PAMELA-F-1): the Byte Buddy backend defines the proxy next to the implementation class when its loader sees the interface, and passes the same test.

**Closed (2026-10-18).** javassist and its work-around were removed from PAMELA 2.0 (PAMELA-F-1); `ProxyBackendTest.testImplementationInAChildClassLoader` passes. The defect comes back if the removal commit is reverted.

### PAMELA-D-5 — A model entity that fails to import breaks every later import  ·  `DONE`

**GitHub:** [openflexo-team/pamela#10](https://github.com/openflexo-team/pamela/issues/10)

**Symptom.** Once a `ModelDefinitionException` was raised while importing an entity (an inconsistent property, a primitive without
default value), every later `PamelaMetaModelLibrary.retrieveMetaModel` of unrelated entities failed with that same exception, in the
same JVM.

**Cause.** `ModelEntityLibrary.importEntity` registers the new entities, then merges their properties; an exception left them in the
library and in `newEntities`, never cleared, so the next import merged the broken entity again.

**Fixed (2026-11-10).** On failure the entities of that import are removed from the library, and `newEntities` is always cleared.
Shown by `TestPersistenceRule.testTransientCannotCarryAnXMLMapping` (an invalid entity on purpose): before the fix, 9 other tests of
pamela-core failed after it.

### PAMELA-D-6 — `ModelExecutionException` loses the cause it wraps, and prints its stack  ·  `DONE`

**GitHub:** [openflexo-team/pamela#11](https://github.com/openflexo-team/pamela/issues/11)

**Symptom (read, audit of `CORE-F-11`, openflexo-core, 2026-11-13).** `ModelExecutionException(Throwable)` (and the
`InvocationTargetException` constructor, which delegates to it) builds a message from the class name and the message of the cause, but
does not pass the cause to `RuntimeException`: `getCause()` is null and the original stack is lost to every caller. It and
`ModelExecutionException(String, Throwable)` also call `e.printStackTrace()`, so the failure is printed on stderr where it is created, before
anyone decides how to report it.

**Fixed (2026-11-14, `CORE-F-11` phase 2).** Every constructor passes the cause to `RuntimeException`, and none prints the stack. Test:
`TestModelExecutionException` (pamela-core).

### PAMELA-D-7 — TypeConverter does not read back the type void, so a concept with a void behaviour cannot be cloned or copied  ·  `DONE`

**GitHub:** [openflexo-team/pamela#16](https://github.com/openflexo-team/pamela/issues/16)

**Symptom (reproduced 2026-11-19, branch 2.0).** Copying a FlexoConcept in the FML editor of Openflexo 3.0 did nothing: `CopyAction.getClipboard()` was null, and `Openflexo.err.log` held `InvalidDataException: Supplied value represents a type not found: void` (`TypeConverter.convertFromString`, called from `CloningHandler.finalizeClone`). Any concept declaring a behaviour returning `void` failed to clone.

**Cause.** `TypeConverter.convertFromString` mapped the primitive names `boolean`, `byte`, `int`, `long`, `short`, `float`, `double` and `char` to their `TYPE`, but not `void`: it fell through to `Class.forName("void")`, which throws. Cloning re-reads a string-convertible `Type` property from its text.

**Fixed (2026-11-19).** `convertFromString` maps `void` to `Void.TYPE` (`convertToString(Void.TYPE)` already gave `void`). `TestTypeConverter.testPrimitiveTypesRoundTrip` checks the round trip of every primitive type and `void`; `TestTypeConverter` 8/8. The openflexo-core test `KnownDefectsCloneVoidBehaviourTest` (fml-parser) was not run: it needs the openflexo-dev composite.

### PAMELA-D-8 — Undoing a deletion leaves the restored objects deleted and their lists in reverse order  ·  `DONE`

**GitHub:** [openflexo-team/pamela#17](https://github.com/openflexo-team/pamela/issues/17)

**Symptom (reproduced 2026-11-19).** In the FML editor of Openflexo 3.0, deleting a concept that contains nested concepts and then
undoing the deletion leaves a wrong model. In the application, a nested concept was printed twice at the root of the VirtualModel. In a
test, the model is inconsistent after the undo:
- every restored object is still marked deleted (`isDeleted() == true`);
- the lists of the restored objects come back in reverse order: the nested concepts of `Root1` are `[Root2, Beta, Alpha]` instead of
  `[Alpha, Beta, Root2]`;
- the restored concept is appended at the end of its container's list instead of going back to its index.

**Verified.** The same scenario gives the same result before and after openflexo-core `CORE-F-19` (openflexo-core#132), which changed
the containment of concepts. Before that change, the flat list of all concepts also came back scrambled. So the cause is in the undo of
a deletion (`DeleteCommand`, `ObjectLifecycleHandler.undelete`, the `undelete()` of the property implementations), not in the FML
model. The exact symptom seen in the application (a concept printed twice) is not reproduced in a test: the application goes through an
action and through the FML editor's re-parse.

**How to reproduce.** `TestUndoDelete` (pamela-core) and `TestUndoDeleteConcept` (openflexo-core, fml-parser): they parse or build a tree of nested objects, record the deletion of the root in the undo manager, undo it, and check the state.

**Cause.** Two independent faults, all in the path of an undo:
- An implementation that overrides `delete()` (as `FlexoConceptImpl` does) reaches the deletion only through `performSuperDelete`, which
  did not record a `DeleteCommand`: the undo had no deletion to undo.
- `RemoveCommand` did not keep the index of the removed value, so its undo appended the value: lists came back in reverse order, and a
  restored object went to the end of its container's list.

**Fixed (2026-11-19).** `performSuperDelete` records the deletion; `RemoveCommand` keeps the index and its undo puts the value back there
(`reindex` of a list no longer requires a `@Reindexer` method); `ObjectLifecycleHandler.undelete` returns `true`. Tests: `TestUndoDelete` (pamela-core, undo and redo of the deletion of a tree of
embedded objects; pamela-core 95/95) and `TestUndoDeleteConcept` (openflexo-core, fml-parser; fml-parser, flexo-foundation-test and
fml-cli-test green). The symptom seen in the application (a concept printed twice) was not re-checked in the running FML editor.

### PAMELA-D-9 — After a move, detaching an object no longer resets its single inverse property  ·  `DONE`

**GitHub:** [openflexo-team/pamela#18](https://github.com/openflexo-team/pamela/issues/18)

**Symptom (found 2026-11-20, review of CORE-F-19 phase 3b; proven 2026-11-22).** After an object has moved to another parent through
the adder of that parent (a single property whose inverse is a list, such as `FlexoConcept.container` ↔ `contents`), detaching it no
longer resets the single property: `parent.removeFromChildren(child)` removes the child from the list but leaves `child.getParent()` on
the parent, `child.setParent(null)` does nothing at all, and deleting the child leaves it in the list of its parent. A move through the
setter is not affected.

**Verified** by `TestReparentThenDetach` (pamela-core, fixture `undodelete.TreeNode`): its three tests of a move through the adder fail
without the fix. In openflexo-core, `FlexoConcept.setContainer` goes through the same path; a concept moved with it could not be
removed from its container (`TestConceptContainment.aMovedConceptCanBeRemovedAndDeleted`, CORE-F-19). `FlexoConcept.delete()` removes
the concept from its container explicitly, so deleting a moved concept was not affected.

**How to reproduce.**
```java
a.addToChildren(c);
b.addToChildren(c);   // moves c: a.children = [], b.children = [c]
c.setParent(null);    // ignored: c.getParent() is still b, and b.children = [c]
```

**Cause.** `DefaultSinglePropertyImplementation.set` guards against loops with `ProxyMethodHandler.getScheduledSets()`: it records
the value being set, and an identical set() met while that entry is there returns at once. The entry was removed only at the start
of the next set() of the property, never at the end of the one that put it. During a move, the remover of the old parent calls back
`set(null)` on the child: that nested call removed the entry of the enclosing set() and left its own (`NULL_OBJECT`), which outlived
both calls. Every later `set(null)` of that property was then taken for a loop.

**Fix.** `set()` keeps the entry of an enclosing set() of the same property and restores it when it ends (`try`/`finally`), so that no
entry outlives the set() that scheduled it. The loop guard inside a set() is unchanged.

### PAMELA-D-10 — A revalidated report leaves its former issues listening to the validated objects  ·  `DONE`

**GitHub:** [openflexo-team/pamela#20](https://github.com/openflexo-team/pamela/issues/20)

**Symptom (found 2026-12-18, CORE-D-108).** Every revalidation of a `ValidationReport` adds property-change listeners to the objects it
validates, and they are never removed: one per issue found by the previous validation, plus one on the root object when the report was
successful (the "consistency check ok" information). A report revalidated at each edit, as the integrated FML editor and the FML
language server do, makes the listeners of a unit pile up.

**Verified.** Found by `TestFMLWorkspaceAnalyses.repeatedAnalysesLeaveNothingBehind` (openflexo-core, fml-lsp) once the validation
warnings of CORE-D-108 were removed: the unit, with no issue left, gets the success information, and its listeners went from 3 after two
analyses to 11 after ten. Before, the leak was on the concepts, where that test does not count. `LibraryTest.testRevalidationLeavesNoListener`
(pamela-core) fails without the fix.

**How to reproduce.** Validate an object with an error, call `revalidate()` five times: the object has five more listeners.

**Cause.** A `ValidationIssue` listens to its object from its construction, to delete itself when the object is deleted. A revalidation
clears the issues of each node (`ValidationNode.clear`, `internallyUnregisterIssue`) and creates new ones, but the former issues were only
taken out of the lists of the node, so they kept listening. Two more leaks of the same kind: a `CompoundIssue` is never registered itself
(only the issues it contains are), so it listened for ever; a node dropped because its object left the model (`_updateChildren`) was taken
out of the tree without being deleted, and kept listening to that object. `ProblemIssue.delete()` also forgot the listeners it puts on its
related objects.

**Fix.** An issue listens to its object (and a `ProblemIssue` to its related objects) while it is in a report: it starts when the report
registers it and stops when the report removes it. A removed issue is not deleted: it keeps its rule and its fix proposals, because callers
reuse it (the FML editor removes the issues of the semantic analysis, revalidates, then adds the same issues again). A compound issue stops listening once its
contained issues are registered. A dropped node is deleted, which also removes it from the index of the report. Tests:
`LibraryTest.testRevalidationLeavesNoListener` and `testRemovedIssuesAndDroppedNodesStopListening` (pamela-core), both failing without the
fix.

### PAMELA-D-11 — "Fix all" fails once the first fix has revalidated the objects of the next issues  ·  `DONE`

**GitHub:** [openflexo-team/pamela#21](https://github.com/openflexo-team/pamela/issues/21)

**Symptom (found 2026-12-18, review of PAMELA-D-10).** "Fix all" of the validation dialog of GINA applies, one after the other, the first fix
proposal of every issue shown. Each fix revalidates its object (and the objects it contains), which replaces their issues: the next issues of
the list are no longer in the report, and their fix failed with a `NullPointerException` in `FixProposal.apply`, after its action had run
but without revalidating. With several proposals on one issue, "fix all" also failed on `fixProposal.getClass()` (no proposal selected).

**Verified.** A probe of the review: a fix applied to an issue that a revalidation has replaced throws the `NullPointerException`.
`LibraryTest.testFixAllAfterARevalidation` (pamela-core) reproduces "fix all" on a library without name (whose fix revalidates the books)
and a book without ISBN.

**How to reproduce.** Validate an object with two fixable issues, one on an object that contains the other; "fix all".

**Cause.** `FixProposal.apply` reads the report of its issue, which a revalidation sets to null; the loop of
`ValidationFIBController.fixIssues` (gina-swing-editor) iterated over the issues as shown before the first fix.

**Fix.** `ValidationReport.applyFixes(issues, preferredProposalClass)` applies "fix all": for each issue shown, it fixes the issue now in the
report for the same object, rule and message (the issue itself when it is still there), and skips it when an earlier fix solved its problem;
`ValidationFIBController.fixIssues` delegates to it. `FixProposal.apply` on an issue that is no longer in a report does nothing and logs a
warning, rather than applying a fix whose problem may be solved already.

### PAMELA-D-14 — Updating an object from another version of itself may overflow the stack  ·  `DONE`

**GitHub:** [openflexo-team/pamela#26](https://github.com/openflexo-team/pamela/issues/26)

**Symptom (found 2026-12-22, FML language server).** Opening `Formose.fml` (formod) gives no diagnostic: `updateWith` ends on a
`StackOverflowError`, whose stack repeats `CompareAndMergeUtils.getDistance` → `getDistanceBetweenListValues` → `match` →
`bruteForceMatch` → `getBestMatch` → `getDistanceBetweenValues`. The error was lost silently until CORE-F-45, which reports it in the document.

**Verified.** Reproduced on the server without technology adapter, before and after CORE-F-45. Not tried with the adapters this unit uses
(REST, docx), whose absence leaves many unresolved objects, nor in the integrated editor, which uses the same update.

**How to reproduce.** Start `fml-lsp` on a folder holding `formod/formod-rc`, open `Formose.fml/Formose.fml`.

**Cause.** A cycle, not a deep graph. In `Formose.fml` the distance between two model slots follows `accessedVirtualModelResource` out of the
unit, into the graph of the resources (directory, contents, dependencies). `visitedObjects` only holds the last object each one was compared
to: when A is compared to B, then to C, the pair (A, B) coming back is not recognised. Besides, a pair reached by several paths was compared
again each time: 950 000 comparisons for 1 011 pairs in 25 s, so the unit ran for more than 45 s, with
or without its adapters.

**Fix.** `CompareAndMergeUtils` keeps, for the duration of one matching of lists, the pairs whose distance is being computed (a pair met again
is a cycle) and the distances already computed (each pair is compared once). `Formose.fml` is analysed in less than a second. Tests:
`TestUpdateWithExternalReferences.cycleOfPairs` and `pairsReachedByManyPaths` (pamela-core), both failing without the fix.
Not chosen: not following the properties declared `ignoreType`, which lost matches of objects that a unit does contain (`WrappedFMLObject`).

**Limits.** The recursion is bounded by the number of pairs: two rings of 60 and 61 objects that refer to each other still overflow (40 and 41
do not). The merge itself, once the lists are matched, has a weakness of its own: PAMELA-D-16.

### PAMELA-D-15 — Updating an object fails on a value that the model factory does not know  ·  `DONE`

**GitHub:** [openflexo-team/pamela#27](https://github.com/openflexo-team/pamela/issues/27)

**Symptom (found 2026-12-23, FML language server).** Opening `Mapping.fml` (city-mapping) or the `DiagramSpecification.fml` units of
integration-tests-rc gives "Internal error of the FML language server". `updateWith` ends on a `NullPointerException` at
`CompareAndMergeUtils.getDistance` (line 590): `source` is null.

**Verified.** Reproduced with the adapters these units use (diagram, EMF, OWL) on the classpath, opened during the load of the workspace or
after it. `BPMNModel.fml` and `ProcessDiagram.fml` (bpmn-modeler) fail too, their stack was not read. Not tried in the integrated editor,
which uses the same update.

**Cause.** The value is not an object of another factory: `getHandler` does not depend on the factory. It is no PAMELA instance at all, but a
plain Java object that implements `AccessibleProxyObject` (`OWLClass`, `OWLObjectProperty`, `EMFClassClass`, `EMFMetaModel`).

**Fix.** Two such objects have a distance of 0 when they are equal, else 1: there is no property to compare. The matching of lists and the two
recursive calls of `updateWith` have the same guard: a plain object is replaced, not updated. The matching also compared the
type of an object with itself instead of the opposite one. Tests: `TestUpdateWithExternalReferences.plainObjectsAreReplaced` and `plainObjectsOfAListAreMatchedByEquality` (pamela-core),
both failing without the fix. `BPMNModel.fml` and `ProcessDiagram.fml` now fail further on, for another reason: CORE-D-124.

### PAMELA-D-17 — An object added at the head of a list by `updateWith` may be placed second  ·  `DONE`

**GitHub:** [openflexo-team/pamela#29](https://github.com/openflexo-team/pamela/issues/29)

**Symptom (found 2026-12-23, analysis of PAMELA-D-14).** A property added before the others in the text of an FML unit may be second in the list
of the updated model: the order of the model is then not the one of the text.

**Verified.** On `City1/View.fml` and `Mapping.fml` (city-mapping), adding a property at the head of the model: the list is `[model1,
probeProperty, model2]` or `[probeProperty, model1, model2]` according to the order in which the other objects were matched.

**How to reproduce.** Merge a text with one more property at the head of a model that has two, and read the list of properties.

**Cause.** The final reindexing of `updateWith` compared the wanted index with the list as it was before the additions, and skipped
the objects that were not in it: the added objects were never moved to their index.

**Fix.** Once the objects are removed and added, the list is put in the order of the new version, by moving as few objects as possible
(those out of the longest sequence already in order): fewer notifications than before. Tests: `TestUpdateWithExternalReferences.addedObjectsAreAtTheirPlace`
(fails without the fix), `movedObjectsAreFollowed`; the expected notifications of `TestUpdateWith` are fewer.

### PAMELA-D-18 — `updateWith` may match an object with a similar one rather than with its own new version  ·  `DONE`

**Symptom (found 2026-12-24, review of PAMELA-D-16).** When a list is merged, an object that was edited may be closer to one of its
neighbours than to its own new version: the two objects then exchange their contents, and whatever refers to them (the instances of an FML
concept) follows the wrong one. Undoing the edit gives the text back, not the objects.

**Verified.** A property added to each concept of the FML units of the workspace, then removed: concepts were exchanged in
`TestVirtualModel.fml` (diagram-ta-test-rc, without its palette binding) and in `TestFMLJSONVM.fml` (json-ta-test-rc) before 022f205, and in
other cases of the first unit since: the distances memorised by PAMELA-D-14 changed which edits were concerned.

**How to reproduce.** `TestMergeKeepsConcepts` (diagram-ta): `String extra;` added to `TestConcept2`. The distance from `TestConcept2` to the new
`TestConcept` was 0.275, from `TestConcept` to itself 0.280.

**Cause.** Three things. The closest pair was taken first, whatever it left to the others. The distance counted properties that always differ
between two parses of the same text (the identifiers given by the resource, the pretty-print delegate) or that count another one twice, and
ignored some real differences (a value against none, a filled list against an empty one), while two default values made two objects alike. Any pair of same type was accepted, however different.

**Fix.** No property is privileged: a renamed object is recognised by its other properties, a moved one wherever it is.

- The matching retained is the one whose total distance is minimal (`OptimalAssignment`), not the closest pair first.
- Two objects at a distance over 0.5 are not the same one: in doubt, the object is new.
- An object that is in both lists is matched with itself.
- The order of the lists decides only between matchings of equal distance.
- An object left alone between the same matched neighbours in both lists, and that differs by a single property, is the same one.
- The model says what the distance ignores, and which properties identify an object: PAMELA-F-6. The noise of the FML and B models is declared so.

Tests: `OptimalAssignmentTest`, `TestUpdateWithWeightsAndIdentifiers`, `TestUpdateWithExternalReferences` (pamela-core),
`TestMergeKeepsConcepts` (openflexo-diagram).

**Limits.** A very small object that is renamed and modified in the same edit is taken for a new one. Several small objects alike, renamed
together, may be exchanged. On 480 edits and undos of 19 units, 16 lose or exchange an object, all in the small concepts of
`TestDrawRectangleScheme.fml`; none gives a wrong order. A single reference may still overwrite another object: PAMELA-D-16.

### PAMELA-D-19 — Redoing a merge may put the added objects at the wrong place  ·  `DONE`

**Symptom (found 2026-12-25, review of PAMELA-D-17).** After `updateWith`, an undo then a redo may leave a list in another order than the
merge gave.

**Verified.** By a probe of the review, on 3 000 random merges: the order after the redo is wrong 622 times (1 016 before PAMELA-D-17). The
undo always gives the former list back. Example: `[dddd, aaaa]` merged to `[aaaa, cccc, dddd, bbbb]` is redone as `[aaaa, cccc, bbbb, dddd]`.
In 21 of these runs, before and after PAMELA-D-17, a `CannotUndoException` is thrown; only one was looked at. Not tried in the FML editor.

**How to reproduce.** Merge the lists of the example under an undo manager, undo, redo, read the list.

**Cause.** A move is recorded as a removal and an addition. The removal remembers the old position for undo (PAMELA-D-8).
The addition lost the destination twice: the handler did not pass it to the command, and `AddCommand.redo()` always appended.

**Fixed (2026-12-27).** Record the index for moves and indexed additions. Redo calls the model adder as before, then restores
the recorded position through the reindexer when the index is non-negative. Ordinary additions still append.

**Checked.** `TestUpdateWithUndoRedo` (pamela-core) checks order and object identity over two undo/redo cycles. Its exhaustive
case takes every ordered pair of different lists made from four distinct names without repetition, including the empty list:
1 344 failures out of 4 160 before the fix, none afterwards. This is a separate sample from the random probe above.
The 21 historical `CannotUndoException` cases were not reproduced. The FML editor was not tested.
