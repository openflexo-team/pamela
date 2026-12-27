package org.openflexo.pamela.test.updatewith6;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.Before;
import org.junit.Test;
import org.openflexo.pamela.PamelaMetaModelLibrary;
import org.openflexo.pamela.factory.EditingContextImpl;
import org.openflexo.pamela.factory.PamelaModelFactory;
import org.openflexo.pamela.undo.CompoundEdit;
import org.openflexo.pamela.undo.UndoManager;

import com.google.common.collect.Collections2;

/** PAMELA-D-19: replaying a merge must restore the very same items at the very same positions. */
public class TestUpdateWithUndoRedo {

	private PamelaModelFactory factory;

	@Before
	public void setUp() throws Exception {
		factory = new PamelaModelFactory(PamelaMetaModelLibrary.retrieveMetaModel(Item.class));
	}

	private Item root(List<String> names) {
		Item root = factory.newInstance(Item.class);
		root.setName("root");
		for (String name : names) {
			Item child = factory.newInstance(Item.class);
			child.setName(name);
			root.addToItems(child);
		}
		return root;
	}

	private static void checkItems(Item root, List<String> names, List<Item> expected) {
		assertEquals(names, root.getItems().stream().map(Item::getName).toList());
		for (int i = 0; i < names.size(); i++) {
			assertSame("item " + i, expected.get(i), root.getItems().get(i));
		}
	}

	private void checkMerge(List<String> before, List<String> after) {
		EditingContextImpl context = new EditingContextImpl();
		factory.setEditingContext(context);
		Item edited = root(before);
		Item parsed = root(after);
		List<Item> original = List.copyOf(edited.getItems());
		UndoManager manager = context.createUndoManager();
		CompoundEdit merge = manager.startRecording("merge");
		edited.updateWith(parsed);
		manager.stopRecording(merge);
		assertEquals(after, edited.getItems().stream().map(Item::getName).toList());
		// D-18 can recognise a rename. Replay must reproduce the identities chosen by the merge.
		List<Item> merged = List.copyOf(edited.getItems());
		for (int i = 0; i < after.size(); i++) {
			int oldIndex = before.indexOf(after.get(i));
			if (oldIndex >= 0) {
				assertSame(original.get(oldIndex), merged.get(i));
			}
		}

		for (int cycle = 0; cycle < 2; cycle++) {
			assertTrue(manager.canUndo());
			manager.undo();
			checkItems(edited, before, original);
			assertTrue(manager.canRedo());
			manager.redo();
			checkItems(edited, after, merged);
		}
	}

	@Test
	public void additionsAndMovesFromDefectReport() {
		checkMerge(List.of("dddd", "aaaa"), List.of("aaaa", "cccc", "dddd", "bbbb"));
	}

	@Test
	public void insertionAtHeadAndInMiddle() {
		checkMerge(List.of("bbbb", "dddd"), List.of("aaaa", "bbbb", "cccc", "dddd"));
	}

	@Test
	public void permutationWithoutAdditions() {
		checkMerge(List.of("aaaa", "bbbb", "cccc"), List.of("cccc", "aaaa", "bbbb"));
	}

	@Test
	public void removalAndAppend() {
		checkMerge(List.of("aaaa", "bbbb", "cccc"), List.of("bbbb", "cccc", "dddd"));
	}

	@Test
	public void allChangesBetweenShortLists() {
		// The prefixes of all permutations give the 65 possible lists without repetitions, including the empty list.
		Set<List<String>> lists = new LinkedHashSet<>();
		for (List<String> order : Collections2.permutations(List.of("aaaa", "bbbb", "cccc", "dddd"))) {
			for (int size = 0; size <= order.size(); size++) {
				lists.add(order.subList(0, size));
			}
		}
		int failures = 0;
		AssertionError firstFailure = null;
		for (List<String> before : lists) {
			for (List<String> after : lists) {
				if (before.equals(after)) {
					continue; // An unchanged list produces no undoable edit.
				}
				try {
					checkMerge(before, after);
				} catch (AssertionError e) {
					if (++failures == 1) {
						firstFailure = new AssertionError(before + " -> " + after, e);
					}
				}
			}
		}
		if (firstFailure != null) {
			throw new AssertionError(failures + " failed merges", firstFailure);
		}
	}
}
