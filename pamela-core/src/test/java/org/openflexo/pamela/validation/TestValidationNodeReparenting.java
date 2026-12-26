/**
 *
 * Copyright (c) 2014, Openflexo
 *
 * This file is part of Pamela-core, a component of the software infrastructure
 * developed at Openflexo.
 *
 *
 * Openflexo is dual-licensed under the European Union Public License (EUPL, either
 * version 1.1 of the License, or any later version ), which is available at
 * https://joinup.ec.europa.eu/software/page/eupl/licence-eupl
 * and the GNU General Public License (GPL, either version 3 of the License, or any
 * later version), which is available at http://www.gnu.org/licenses/gpl.html .
 *
 * You can redistribute it and/or modify under the terms of either of these licenses
 *
 * If you choose to redistribute it and/or modify under the terms of the GNU GPL, you
 * must include the following additional permission.
 *
 *          Additional permission under GNU GPL version 3 section 7
 *
 *          If you modify this Program, or any covered work, by linking or
 *          combining it with software containing parts covered by the terms
 *          of EPL 1.0, the licensors of this Program grant you additional permission
 *          to convey the resulting work. *
 *
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE.
 *
 * See http://www.openflexo.org/license.html for details.
 *
 *
 * Please contact Openflexo (openflexo-contacts@openflexo.org)
 * or visit www.openflexo.org if you need additional information.
 *
 */

package org.openflexo.pamela.validation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import org.junit.Test;
import org.openflexo.pamela.PamelaMetaModelLibrary;
import org.openflexo.pamela.annotations.DefineValidationRule;
import org.openflexo.pamela.validation.ValidationReport.ValidationNode;
import org.openflexo.toolbox.HasPropertyChangeSupport;

public class TestValidationNodeReparenting {

	@Test
	public void movesSubtreeWhenDestinationIsVisitedFirst() throws Exception {
		checkSiblingMove(true);
	}

	@Test
	public void movesSubtreeWhenSourceIsVisitedFirst() throws Exception {
		checkSiblingMove(false);
	}

	private void checkSiblingMove(boolean destinationFirst) throws Exception {
		Item leaf = new Item(true);
		Item moved = new Item(true, leaf);
		Item source = new Item(false, moved);
		Item destination = new Item(false);
		Item root = destinationFirst ? new Item(false, destination, source) : new Item(false, source, destination);
		ValidationReport report = validate(root);

		ValidationNode<Item> movedNode = report.getValidationNode(moved);
		ValidationNode<Item> leafNode = report.getValidationNode(leaf);
		assertEquals(2, report.getErrorsCount());
		assertEquals(2, report.errorIssuesRegarding(source).size());
		assertTrue(report.errorIssuesRegarding(destination).isEmpty());

		source.children.remove(moved);
		destination.children.add(moved);
		report.revalidate();

		assertSame(movedNode, report.getValidationNode(moved));
		assertSame(leafNode, report.getValidationNode(leaf));
		assertTrue(report.getValidationNode(source).getChildNodes().isEmpty());
		assertEquals(List.of(movedNode), report.getValidationNode(destination).getChildNodes());
		assertEquals(List.of(leafNode), movedNode.getChildNodes());
		assertTrue(report.errorIssuesRegarding(source).isEmpty());
		assertEquals(2, report.errorIssuesRegarding(destination).size());
		assertEquals(2, report.getErrorsCount());
		assertEquals(1, countNodeListeners(moved));
		assertEquals(1, countNodeListeners(leaf));

		// Subtrees with no new parent must still be removed completely.
		destination.children.clear();
		report.revalidate();
		assertNull(report.getValidationNode(moved));
		assertNull(report.getValidationNode(leaf));
		assertEquals(0, report.getErrorsCount());
		assertEquals(0, moved.changeSupport.getPropertyChangeListeners().length);
		assertEquals(0, leaf.changeSupport.getPropertyChangeListeners().length);
	}

	@Test
	public void movesDirectChildWhileValidatingAnEarlierSibling() throws Exception {
		Item moved = new Item(true);
		Item destination = new Item(false);
		Item root = new Item(false, destination, moved);
		ValidationReport report = validate(root);
		ValidationNode<Item> movedNode = report.getValidationNode(moved);

		destination.onValidation = () -> {
			root.children.remove(moved);
			destination.children.add(moved);
		};
		report.revalidate();

		assertSame(movedNode, report.getValidationNode(moved));
		assertEquals(List.of(movedNode), report.getValidationNode(destination).getChildNodes());
		assertFalse(report.getRootNode().getChildNodes().contains(movedNode));
		assertEquals(1, report.getErrorsCount());
	}

	@Test
	public void leavesSharedAndBackReferencesOutOfTheValidationTree() throws Exception {
		Item shared = new Item(true);
		Item owner = new Item(false, shared);
		Item other = new Item(false, shared);
		Item root = new Item(false, owner, other);
		shared.children.add(root);
		ValidationReport report = validate(root);
		report.revalidate();

		assertEquals(List.of(report.getValidationNode(shared)), report.getValidationNode(owner).getChildNodes());
		assertTrue(report.getValidationNode(other).getChildNodes().isEmpty());
		assertTrue(report.getValidationNode(shared).getChildNodes().isEmpty());
		assertEquals(1, report.getErrorsCount());
	}

	private static long countNodeListeners(Item item) {
		return Arrays.stream(item.changeSupport.getPropertyChangeListeners()).filter(ValidationNode.class::isInstance).count();
	}

	private static ValidationReport validate(Item root) throws Exception {
		ValidationModel model = new ValidationModel(PamelaMetaModelLibrary.retrieveMetaModel()) {
			private final ValidationRuleSet<Item> rules = new ValidationRuleSet<>(Item.class);

			@Override
			@SuppressWarnings("unchecked")
			public <V extends Validable> ValidationRuleSet<? super V> getRuleSet(V object) {
				return (ValidationRuleSet<? super V>) rules;
			}

			@Override
			protected boolean shouldNotifyValidation(Validable next) {
				return false;
			}

			@Override
			public boolean fixAutomaticallyIfOneFixProposal() {
				return false;
			}

			@Override
			public String localizedInContext(String key, Object context) {
				return key;
			}
		};
		return model.validate(root);
	}

	public static class Item implements Validable, HasPropertyChangeSupport {
		private final boolean invalid;
		private Runnable onValidation = () -> { };
		private final List<Item> children;
		private final PropertyChangeSupport changeSupport = new PropertyChangeSupport(this);

		Item(boolean invalid, Item... children) {
			this.invalid = invalid;
			this.children = new ArrayList<>(Arrays.asList(children));
		}

		@Override
		public Collection<? extends Validable> getEmbeddedValidableObjects() {
			return children;
		}

		@Override
		public boolean isDeleted() {
			return false;
		}

		@Override
		public PropertyChangeSupport getPropertyChangeSupport() {
			return changeSupport;
		}

		@Override
		public String getDeletedProperty() {
			return ValidationReport.DELETED_PROPERTY;
		}

		@DefineValidationRule
		public static class CheckItem extends ValidationRule<CheckItem, Item> {
			public CheckItem() {
				super(Item.class, "check_item");
			}

			@Override
			public ValidationIssue<CheckItem, Item> applyValidation(Item item) {
				item.onValidation.run();
				return item.invalid ? new ValidationError<>(this, item, "invalid_item") : null;
			}
		}
	}
}
