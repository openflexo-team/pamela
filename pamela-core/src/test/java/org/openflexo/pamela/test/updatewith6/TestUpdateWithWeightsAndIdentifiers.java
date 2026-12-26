package org.openflexo.pamela.test.updatewith6;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Before;
import org.junit.Test;
import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.PamelaMetaModelLibrary;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.pamela.factory.CompareAndMergeUtils;
import org.openflexo.pamela.factory.PamelaModelFactory;

/**
 * How updateWith() recognizes the objects of a list: the weight of the properties and the identifiers declared by the model, what counts in
 * the distance, and the place of the objects when their contents are too poor (PAMELA-D-18, PAMELA-F-6)
 */
public class TestUpdateWithWeightsAndIdentifiers {

	private PamelaModelFactory factory;

	@Before
	public void setUp() throws Exception {
		factory = new PamelaModelFactory(PamelaMetaModelLibrary.retrieveMetaModel(Item.class, KeyItem.class, SpecialItem.class,
				PlainKeyItem.class, KeyThenPlainItem.class, PlainThenKeyItem.class));
	}

	private Item item(String name, String contents, Item... items) {
		return fill(factory.newInstance(Item.class), name, contents, items);
	}

	private KeyItem keyItem(String domain, String key, String name, String contents) {
		KeyItem returned = factory.newInstance(KeyItem.class);
		returned.setDomain(domain);
		returned.setKey(key);
		return fill(returned, name, contents);
	}

	private static <I extends Item> I fill(I item, String name, String contents, Item... items) {
		item.setName(name);
		item.setContents(contents);
		for (Item child : items) {
			item.addToItems(child);
		}
		return item;
	}

	private double distance(Item item1, Item item2) {
		return CompareAndMergeUtils.getDistance(factory, item1, item2);
	}

	/** Merge both versions, and check that each item is the expected one, null for a new one */
	private static void check(Item edited, Item parsed, Item... expected) {
		Item[] former = edited.getItems().toArray(new Item[0]);
		edited.updateWith(parsed);
		assertEquals(expected.length, edited.getItems().size());
		for (int i = 0; i < expected.length; i++) {
			Item item = edited.getItems().get(i);
			if (expected[i] != null) {
				assertSame("item " + i, expected[i], item);
			}
			else {
				for (Item formerItem : former) {
					assertNotSame("item " + i, formerItem, item);
				}
			}
		}
	}

	// Weights

	@Test
	public void aPropertyWithoutWeightIsIgnoredByTheDistanceOnly() {
		Item item1 = item("name", "contents", item("child", "x")), item2 = item("name", "contents", item("child", "x"));
		item1.setVersion("1");
		item2.setVersion("2");
		item1.getItems().get(0).setVersion("3");
		item2.getItems().get(0).setVersion("4");

		assertEquals(0, distance(item1, item2), 0);
		assertFalse(item1.equalsObject(item2));

		Item child = item1.getItems().get(0);
		item1.updateWith(item2);
		assertEquals("2", item1.getVersion());
		assertSame(child, item1.getItems().get(0));
		assertEquals("4", child.getVersion());
	}

	@Test
	public void theWeightIsInheritedUnlessTheGetterIsDeclaredAgain() throws Exception {
		assertEquals(0, factory.getModelContext().getModelEntity(KeyItem.class).getModelProperty(Item.VERSION).getDistanceWeight(), 0);
		org.openflexo.pamela.model.ModelEntity<SpecialItem> entity = factory.getModelContext().getModelEntity(SpecialItem.class);
		assertEquals(Getter.COMPUTED_WEIGHT, entity.getModelProperty(Item.VERSION).getDistanceWeight(), 0);
		assertEquals(3, entity.getModelProperty(Item.CONTENTS).getDistanceWeight(), 0);
		assertEquals(Getter.COMPUTED_WEIGHT, entity.getModelProperty(Item.NAME).getDistanceWeight(), 0);
		assertTrue(entity.getModelProperty(KeyItem.KEY).isIdentifier());
		assertFalse(entity.getModelProperty(Item.NAME).isIdentifier());

		SpecialItem item1 = fill(factory.newInstance(SpecialItem.class), "name", "aaaa");
		SpecialItem item2 = fill(factory.newInstance(SpecialItem.class), "name", "bbbb");
		assertEquals(0.75, distance(item1, item2), 1e-9);
	}

	/** Entities that no factory of the other tests knows: they cannot be built */
	@ModelEntity
	public interface NegativeWeightItem extends AccessibleProxyObject {
		@Getter(value = "name", distanceWeight = -2)
		String getName();
	}

	@ModelEntity
	public interface NotANumberWeightItem extends AccessibleProxyObject {
		@Getter(value = "name", distanceWeight = Double.NaN)
		String getName();
	}

	@ModelEntity
	public interface InfiniteWeightItem extends AccessibleProxyObject {
		@Getter(value = "name", distanceWeight = Double.POSITIVE_INFINITY)
		String getName();
	}

	@Test
	public void anInvalidWeightIsRefused() {
		for (Class<?> invalid : new Class<?>[] { NegativeWeightItem.class, NotANumberWeightItem.class, InfiniteWeightItem.class }) {
			try {
				PamelaMetaModelLibrary.retrieveMetaModel(invalid);
				fail(invalid.getSimpleName() + " should be refused");
			} catch (ModelDefinitionException e) {
				assertTrue(e.getMessage(), e.getMessage().contains("distanceWeight"));
			}
		}
	}

	// Distance

	/** An empty list compared to a filled one, or a value compared to none, are differences in both directions */
	@Test
	public void whatOnlyOneObjectHasIsADifference() {
		assertEquals(0.5, distance(item("name", null), item("name", null, item("child", null))), 1e-9);
		assertEquals(0.5, distance(item("name", null, item("child", null)), item("name", null)), 1e-9);
		assertEquals(0.5, distance(item("name", null), item("name", "contents")), 1e-9);
		assertEquals(0.5, distance(item("name", "contents"), item("name", null)), 1e-9);
	}

	/** Two default values do not make two objects alike, as two null values */
	@Test
	public void defaultValuesAreIgnored() {
		Item item1 = item("aaaa", null), item2 = item("bbbb", null);
		assertEquals(1, distance(item1, item2), 1e-9);
		item1.setSize(5);
		item2.setSize(5);
		assertEquals(0.5, distance(item1, item2), 1e-9);
	}

	// Identifiers

	@Test
	public void anInheritedIdentifierDoesNotDependOnTheOrderOfTheParents() throws Exception {
		assertTrue(factory.getModelContext().getModelEntity(KeyThenPlainItem.class).getModelProperty(KeyItem.KEY).isIdentifier());
		assertTrue(factory.getModelContext().getModelEntity(PlainThenKeyItem.class).getModelProperty(KeyItem.KEY).isIdentifier());
		assertFalse(factory.getModelContext().getModelEntity(PlainKeyItem.class).getModelProperty(KeyItem.KEY).isIdentifier());
	}

	@Test
	public void sameIdentifiersMakeTheSameObject() {
		KeyItem a = keyItem("d", "1", "aaaa", "xxxx"), b = keyItem("d", "2", "bbbb", "yyyy");
		check(item("root", null, a, b), item("root", null, keyItem("d", "2", "aaaa", "xxxx"), keyItem("d", "1", "zzzz", "zzzz")), b, a);
		assertEquals("zzzz", a.getContents());
	}

	/** Even when nothing else differs, at the same place */
	@Test
	public void differentIdentifiersMakeDistinctObjects() {
		KeyItem a = keyItem("d", "1", "aaaa", "xxxx"), b = keyItem("d", "2", "bbbb", "yyyy");
		check(item("root", null, a, b), item("root", null, keyItem("d", "3", "aaaa", "xxxx"), keyItem("e", "2", "bbbb", "yyyy")), null, null);
	}

	@Test
	public void withoutIdentifierTheContentsDecide() {
		KeyItem a = keyItem("d", null, "aaaa", "xxxx"), b = keyItem("d", null, "bbbb", "yyyy");
		check(item("root", null, a, b), item("root", null, keyItem("d", "2", "bbbb", "yyyy"), keyItem("d", null, "aaaa", "xxxx")), b, a);
	}

	@Test
	public void theContentsDecideBetweenObjectsOfSameIdentifier() {
		KeyItem a = keyItem("d", "1", "aaaa", "xxxx"), b = keyItem("d", "1", "bbbb", "yyyy"), c = keyItem("d", "2", "cccc", "zzzz");
		check(item("root", null, a, b, c), item("root", null, keyItem("d", "2", "bbbb", "yyyy"), keyItem("d", "1", "bbbb", "yyyy"),
				keyItem("d", "1", "aaaa", "xxxx")), c, b, a);
	}

	// Place of the objects

	/** An empty object is only a name: once renamed, its place tells what it is */
	@Test
	public void anEmptyObjectIsRenamed() {
		Item a = item("aaaa", null), b = item("bbbb", null), c = item("cccc", null);
		check(item("root", null, a, b, c), item("root", null, item("aaaa", null), item("zzzz", null), item("cccc", null)), a, b, c);
		assertEquals("zzzz", b.getName());
	}

	/** In doubt, another object: two differences, or other contents under another name */
	@Test
	public void anObjectIsReplacedByAnotherOne() {
		Item a = item("aaaa", null), b = item("bbbb", null), c = item("cccc", null);
		check(item("root", null, a, b, c), item("root", null, item("aaaa", null), item("zzzz", "contents"), item("cccc", null)), a, null, c);
		a = item("aaaa", null);
		b = item("bbbb", "yyyy");
		check(item("root", null, a, b), item("root", null, item("aaaa", null), item("zzzz", "tttt")), a, null);
	}

	/** Nothing tells which one is which: they are not taken for one another */
	@Test
	public void severalEmptyObjectsAreRenamed() {
		Item a = item("aaaa", null), b = item("bbbb", null);
		check(item("root", null, a, b), item("root", null, item("yyyy", null), item("zzzz", null)), null, null);
	}

	/** Not at the same place: between other neighbours */
	@Test
	public void anEmptyObjectIsRenamedAndMoved() {
		Item a = item("aaaa", null), b = item("bbbb", null), c = item("cccc", null);
		check(item("root", null, a, b, c), item("root", null, item("aaaa", null), item("cccc", null), item("zzzz", null)), a, c, null);
	}
}
