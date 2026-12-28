package org.openflexo.pamela.test.updatewith5;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.PamelaMetaModelLibrary;
import org.openflexo.pamela.factory.EditingContextImpl;
import org.openflexo.pamela.factory.PamelaModelFactory;
import org.openflexo.pamela.undo.CompoundEdit;
import org.openflexo.pamela.undo.UndoManager;

/**
 * updateWith() between two versions of an object that refer to objects outside of them: plain Java objects that have no PAMELA handler
 * (PAMELA-D-15), and a graph of objects with cycles (PAMELA-D-14)
 */
public class TestUpdateWithExternalReferences {

	private PamelaModelFactory factory;

	@Before
	public void setUp() throws Exception {
		factory = new PamelaModelFactory(PamelaMetaModelLibrary.retrieveMetaModel(Document.class, Slot.class, Resource.class));
	}

	/** An object that has the interface of the PAMELA instances and is not one; two of them are equal when they have the same name */
	private static AccessibleProxyObject plainObject(String name) {
		return (AccessibleProxyObject) Proxy.newProxyInstance(TestUpdateWithExternalReferences.class.getClassLoader(),
				new Class<?>[] { AccessibleProxyObject.class }, (proxy, method, args) -> {
					switch (method.getName()) {
						case "equals":
							return args[0] != null && Proxy.isProxyClass(args[0].getClass()) && name.equals(args[0].toString());
						case "equalsObject":
							return proxy.equals(args[0]);
						case "hashCode":
							return name.hashCode();
						case "toString":
							return name;
						default:
							return null;
					}
				});
	}

	private Slot slot(String name, Resource resource, AccessibleProxyObject external) {
		Slot slot = factory.newInstance(Slot.class);
		slot.setName(name);
		slot.setResource(resource);
		slot.setExternal(external);
		return slot;
	}

	private Document document(Slot... slots) {
		Document document = factory.newInstance(Document.class);
		for (Slot slot : slots) {
			document.addToSlots(slot);
		}
		return document;
	}

	/** PAMELA-D-15: the slots are matched although they refer to different plain objects, and get the new ones */
	@Test
	public void plainObjectsAreReplaced() {
		AccessibleProxyObject x = plainObject("x"), y = plainObject("y"), z = plainObject("z");
		Slot first = slot("first", null, x), second = slot("second", null, y);
		Document edited = document(first, second);

		edited.updateWith(document(slot("first", null, x), slot("second", null, z)));

		assertEquals(Arrays.asList(first, second), edited.getSlots());
		assertSame(x, first.getExternal());
		assertSame(z, second.getExternal());
	}

	/** PAMELA-D-15: plain objects in a list are matched when they are equal, else removed and added */
	@Test
	public void plainObjectsOfAListAreMatchedByEquality() {
		AccessibleProxyObject x = plainObject("x"), y = plainObject("y"), z = plainObject("z");
		Document edited = document();
		edited.addToExternals(x);
		edited.addToExternals(y);
		Document parsed = document();
		parsed.addToExternals(plainObject("x"));
		parsed.addToExternals(z);

		edited.updateWith(parsed);

		assertEquals(Arrays.asList(x, z), edited.getExternals());
		assertSame(x, edited.getExternals().get(0));
	}

	/** Resources that refer to each other in a ring; returns the first one */
	private Resource ring(String name, int size) {
		Resource first = resource(name + 0), last = first;
		for (int i = 1; i < size; i++) {
			Resource resource = resource(name + i);
			last.setNext(resource);
			last = resource;
		}
		last.setNext(first);
		return first;
	}

	/** Layers of two resources that depend on both resources of the next layer; returns a resource of the first layer */
	private Resource layers(String name, int depth) {
		Resource[] next = null;
		for (int i = depth - 1; i >= 0; i--) {
			Resource[] layer = { resource(name + i + "a"), resource(name + i + "b") };
			if (next != null) {
				for (Resource resource : layer) {
					resource.addToDependencies(next[0]);
					resource.addToDependencies(next[1]);
				}
			}
			next = layer;
		}
		return next[0];
	}

	private Resource resource(String name) {
		Resource resource = factory.newInstance(Resource.class);
		resource.setName(name);
		return resource;
	}

	/** The slots are matched, and the resources, shared by the two versions, are left as they are */
	private void checkUpdate(Resource r1, Resource r2) {
		Slot first = slot("first", r1, null), second = slot("second", r2, null);
		Document edited = document(first, second);

		edited.updateWith(document(slot("first", r1, null), slot("second", r2, null), slot("third", r2, null)));

		assertEquals(3, edited.getSlots().size());
		assertSame(first, edited.getSlots().get(0));
		assertSame(second, edited.getSlots().get(1));
		assertEquals("third", edited.getSlots().get(2).getName());
		assertSame(r1, first.getResource());
		assertSame(r2, second.getResource());
	}

	/**
	 * PAMELA-D-14: in rings of 2 and 3 resources, each resource of the first is compared to all those of the second before the first pair
	 * comes back: remembering only the last object it was compared to does not tell the cycle
	 */
	@Test(timeout = 30000)
	public void cycleOfPairs() {
		Resource r1 = ring("alpha", 2), r2 = ring("beta", 3);
		checkUpdate(r1, r2);
		assertEquals("alpha0", r1.getName());
		assertEquals("alpha0", r1.getNext().getNext().getName());
		assertEquals("beta0", r2.getName());
		assertEquals("beta0", r2.getNext().getNext().getNext().getName());
	}

	/** PAMELA-D-14: the paths double at each layer, and the pairs do not: each pair must be compared once */
	@Test(timeout = 30000)
	public void pairsReachedByManyPaths() {
		checkUpdate(layers("alpha", 40), layers("beta", 40));
	}

	/** Merge both versions, and check that the slots are the expected ones, in the order of the new version; null stands for a new slot */
	private void checkSlots(Document edited, Document parsed, Slot... expected) {
		List<String> names = new ArrayList<>();
		for (Slot slot : parsed.getSlots()) {
			names.add(slot.getName());
		}

		edited.updateWith(parsed);

		assertEquals(expected.length, edited.getSlots().size());
		for (int i = 0; i < expected.length; i++) {
			assertEquals(names.get(i), edited.getSlots().get(i).getName());
			if (expected[i] != null) {
				assertSame(expected[i], edited.getSlots().get(i));
			}
		}
	}

	/**
	 * PAMELA-D-18: the second slot is closer to the new version of the first one (5 letters of 20) than the first one itself (6), but that
	 * would leave its own version (7) to the first slot, which is far from it: the matching of the whole list matters
	 */
	@Test
	public void theBestMatchingOfTheListIsRetained() {
		Slot first = slot("yyyyywwwwwwxxxxxxxxx", null, null), second = slot("xxxxxxxxxxxxxxxxxxxx", null, null);
		checkSlots(document(first, second), document(slot("yyyyyxxxxxxxxxxxxxxx", null, null), slot("xxxxxxxxxxxxxzzzzzzz", null, null)),
				first, second);
	}

	/** PAMELA-D-18: x must be matched with itself even if matching it with y and z with x would be as good. */
	@Test
	public void anObjectOfBothListsIsMatchedWithItself() {
		Resource x = resource("cccccccccc"), z = resource("zzcccccccc"), y = resource("ccccccccyy");
		Resource edited = resource("root"), parsed = resource("root");
		edited.addToContents(x);
		edited.addToContents(z);
		parsed.addToContents(y);
		parsed.addToContents(x);

		edited.updateWith(parsed);

		assertEquals("cccccccccc", x.getName());
		assertEquals(2, edited.getContents().size());
		assertSame(x, edited.getContents().get(1));
	}

	/** PAMELA-D-16: the same edit on a list of links changes the links alone. */
	@Test
	public void movingOneDependencyDoesNotOverwriteAnother() {
		Resource x = resource("cccccccccc"), z = resource("zzcccccccc"), y = resource("ccccccccyy");
		Resource edited = withDependencies(resource("root"), x, z);
		edited.updateWith(withDependencies(resource("root"), y, x));

		assertEquals("cccccccccc", x.getName());
		assertEquals("zzcccccccc", z.getName());
		assertDependencies(edited, y, x);
	}

	/** Two slots alike are renamed together: only their order tells one from the other */
	@Test
	public void theOrderDecidesBetweenEquivalentMatchings() {
		AccessibleProxyObject x = plainObject("x");
		Slot node1 = slot("node1", null, x), node2 = slot("node2", null, x), node3 = slot("node3", null, x), node4 = slot("node4", null, x);
		checkSlots(document(node1, node2, node3, node4),
				document(slot("node1", null, x), slot("fooA", null, x), slot("fooB", null, x), slot("node4", null, x)), node1, node2, node3,
				node4);
	}

	/** A slot that is moved, and another one that is moved and renamed, are the same slots at their new place */
	@Test
	public void movedObjectsAreFollowed() {
		AccessibleProxyObject x = plainObject("x"), y = plainObject("y"), z = plainObject("z");
		Slot alpha = slot("alpha", null, x), beta = slot("beta", null, y), gamma = slot("gamma", null, z);
		checkSlots(document(alpha, beta, gamma), document(slot("gamma", null, z), slot("omega", null, x), slot("beta", null, y)), gamma,
				alpha, beta);
	}

	/**
	 * Two large objects that only differ by their name exchange their places: each one is followed, although that name weighs very little in
	 * the distance
	 */
	@Test
	public void largeObjectsExchangingTheirPlacesAreFollowed() {
		Resource[] content = new Resource[200];
		for (int i = 0; i < content.length; i++) {
			content[i] = resource("content" + i);
		}
		Resource first = large("large1", content), second = large("large2", content);
		Resource edited = resource("root"), parsed = resource("root");
		Resource[] between = new Resource[8];
		edited.addToContents(first);
		parsed.addToContents(large("large2", content));
		for (int i = 0; i < between.length; i++) {
			between[i] = resource("between" + i);
			edited.addToContents(between[i]);
			parsed.addToContents(between[i]);
		}
		edited.addToContents(second);
		parsed.addToContents(large("large1", content));

		edited.updateWith(parsed);

		assertSame(second, edited.getContents().get(0));
		assertSame(first, edited.getContents().get(9));
		assertEquals("large1", first.getName());
		assertEquals("large2", second.getName());
	}

	private Resource large(String name, Resource... content) {
		Resource returned = resource(name);
		for (Resource resource : content) {
			returned.addToDependencies(resource);
		}
		return returned;
	}

	/** PAMELA-D-17: the added objects are where the new version has them */
	@Test
	public void addedObjectsAreAtTheirPlace() {
		AccessibleProxyObject x = plainObject("x"), y = plainObject("y");
		Slot alpha = slot("alpha", null, x), beta = slot("beta", null, y);
		checkSlots(document(alpha, beta), document(slot("new", null, null), slot("alpha", null, x), slot("other", null, null),
				slot("beta", null, y), slot("last", null, null)), null, alpha, null, beta, null);
		alpha = slot("alpha", null, x);
		beta = slot("beta", null, y);
		checkSlots(document(alpha, beta), document(slot("new", null, null), slot("beta", null, y), slot("alpha", null, x)), null, beta,
				alpha);
	}

	/** PAMELA-D-16: moving one reference must leave the former target and its other users alone. */
	@Test
	public void redirectingOneOfTwoReferencesDoesNotEditTheirTarget() {
		Resource shared = resource("old"), replacement = resource("new");
		Slot first = slot("first", shared, null), second = slot("second", shared, null);
		Document edited = document(first, second);

		edited.updateWith(document(slot("first", replacement, null), slot("second", shared, null)));

		assertSame(first, edited.getSlots().get(0));
		assertSame(second, edited.getSlots().get(1));
		assertSame(replacement, first.getResource());
		assertSame(shared, second.getResource());
		assertEquals("old", shared.getName());
	}

	@Test
	public void equalTargetsAreDistinctReferences() {
		EditingContextImpl context = new EditingContextImpl();
		factory.setEditingContext(context);
		Resource former = resource("same"), other = resource("same");
		Slot edited = slot("slot", former, null);
		Slot parsed = slot("slot", other, null);
		UndoManager undo = context.createUndoManager();
		CompoundEdit edit = undo.startRecording("redirect");
		edited.updateWith(parsed);
		undo.stopRecording(edit);
		assertSame(other, edited.getResource());
		undo.undo();
		assertSame(former, edited.getResource());
		undo.redo();
		assertSame(other, edited.getResource());
	}

	@Test
	public void aReferenceCanBeClearedAndRestored() {
		Resource former = resource("old");
		Slot edited = slot("slot", former, null);
		edited.updateWith(slot("slot", null, null));
		assertNull(edited.getResource());
		edited.updateWith(slot("slot", former, null));
		assertSame(former, edited.getResource());
	}

	@Test(timeout = 30000)
	public void aSelfReferenceBecomesARingAndBack() {
		Resource edited = ring("a", 1), parsed = ring("p", 2);
		Resource added = parsed.getNext();
		edited.updateWith(parsed);
		assertEquals("p0", edited.getName());
		assertSame(added, edited.getNext());
		assertSame(edited, added.getNext());

		edited.updateWith(ring("b", 1));
		assertSame(edited, edited.getNext());
		assertEquals("p1", added.getName());
	}

	private static Resource withDependencies(Resource owner, Resource... targets) {
		for (Resource target : targets) {
			owner.addToDependencies(target);
		}
		return owner;
	}

	private static void assertDependencies(Resource owner, Resource... expected) {
		assertEquals(expected.length, owner.getDependencies().size());
		for (int i = 0; i < expected.length; i++) {
			assertSame("dependency " + i, expected[i], owner.getDependencies().get(i));
		}
	}

	@Test
	public void externalDependenciesAreNotMergedEvenWhenEqual() {
		Resource shared = resource("same"), replacement = resource("same");
		Resource edited = withDependencies(resource("root"), shared);
		edited.setNext(shared);
		Resource parsed = withDependencies(resource("root"), replacement);
		parsed.setNext(shared);

		edited.updateWith(parsed);

		assertDependencies(edited, replacement);
		assertSame(shared, edited.getNext());
		assertDependencies(parsed, replacement);
	}

	@Test(timeout = 30000)
	public void listCycleCanChangeLength() {
		Resource edited = resource("root");
		edited.addToDependencies(edited);
		Resource parsed = resource("root");
		Resource added = withDependencies(resource("other"), parsed);
		parsed.addToDependencies(added);

		edited.updateWith(parsed);
		assertDependencies(edited, added);
		assertDependencies(added, edited);

		Resource loop = resource("root");
		edited.updateWith(withDependencies(loop, loop));
		assertDependencies(edited, edited);
		assertEquals("other", added.getName());
	}

	@Test
	public void repeatedLinksKeepTheirOrderAndMultiplicity() {
		Resource a = resource("a"), b = resource("b");
		Resource edited = withDependencies(resource("root"), a, b, a);
		edited.updateWith(withDependencies(resource("root"), b, a, b, a));
		assertDependencies(edited, b, a, b, a);
		edited.updateWith(withDependencies(resource("root"), b));
		assertDependencies(edited, b);
	}

	@Test
	public void orderedReferencesSurviveUndoAndRedo() {
		EditingContextImpl context = new EditingContextImpl();
		factory.setEditingContext(context);
		Resource a = resource("a"), b = resource("b"), c = resource("c"), d = resource("d");
		Resource edited = withDependencies(resource("root"), a, b, c);
		Resource parsed = withDependencies(resource("root"), c, d, a);
		UndoManager undo = context.createUndoManager();
		CompoundEdit edit = undo.startRecording("change dependencies");
		edited.updateWith(parsed);
		undo.stopRecording(edit);
		assertDependencies(edited, c, d, a);
		undo.undo();
		assertDependencies(edited, a, b, c);
		undo.redo();
		assertDependencies(edited, c, d, a);
		assertEquals("b", b.getName());

		edited.updateWith(resource("root"));
		assertDependencies(edited);
	}

	@Test
	public void listsAndSingleReferencesShareTheMatchedTarget() {
		Resource a = resource("alpha"), b = resource("beta");
		Resource a2 = resource("alpha"), b2 = resource("beta");
		Resource edited = withDependencies(resource("root"), a);
		edited.addToContents(a);
		edited.addToContents(b);
		Resource parsed = withDependencies(resource("root"), b2, a2);
		parsed.addToContents(a2);
		parsed.addToContents(b2);
		parsed.setNext(b2);
		Resource added = withDependencies(resource("new"), b2);
		parsed.addToContents(added);

		edited.updateWith(parsed);

		assertSame(a, edited.getContents().get(0));
		assertSame(b, edited.getContents().get(1));
		assertSame(added, edited.getContents().get(2));
		assertSame(b, edited.getNext());
		assertDependencies(edited, b, a);
		assertDependencies(added, b);
		assertDependencies(parsed, b2, a2);
		assertEquals("alpha", a.getName());
	}

	/** The target may be matched after the objects referring to it. */
	@Test
	public void referencesConvergeOnTheSameEditedObject() {
		Resource edited = resource("root"), parsed = resource("root");
		Resource a = resource("alpha"), b = resource("beta");
		Resource a2 = resource("alpha"), b2 = resource("beta");
		edited.addToContents(a);
		edited.addToContents(b);
		parsed.addToContents(a2);
		parsed.addToContents(b2);
		edited.setNext(a);
		parsed.setNext(b2);
		a2.setNext(b2);

		edited.updateWith(parsed);

		assertSame(a, edited.getContents().get(0));
		assertSame(b, edited.getContents().get(1));
		assertSame(b, edited.getNext());
		assertSame(b, a.getNext());
		assertEquals("alpha", a.getName());
	}
}
