package org.openflexo.pamela.test.updatewith5;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.lang.reflect.Proxy;
import java.util.Arrays;

import org.junit.Before;
import org.junit.Test;
import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.PamelaMetaModelLibrary;
import org.openflexo.pamela.factory.PamelaModelFactory;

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
}
