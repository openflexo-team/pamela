/**
 * 
 * Copyright (c) 2013-2014, Openflexo
 * Copyright (c) 2012-2012, AgileBirds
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

package org.openflexo.pamela.factory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openflexo.connie.DataBinding;
import org.openflexo.connie.type.TypeUtils;
import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.exceptions.InvalidDataException;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.pamela.model.ModelProperty;
import org.openflexo.toolbox.StringUtils;

/**
 * Contains utils in the context of compare and merge features
 * 
 * @author sylvain
 *
 */
public class CompareAndMergeUtils {

	/**
	 * Called to update source object while comparing it to opposite object, (which must be of right type!), examining each property
	 * values.<br>
	 * Collections are handled while trying to match updated objects with a given strategy<br>
	 * Perform required changes on this object so that at the end of the call, equalsObject(object) shoud return true<br>
	 * Also perform required notifications, so that it is safe to call that method in a deployed environment
	 * 
	 * @param <I>
	 *            type of object beeing handled
	 * @param obj
	 *            object to update with, which must be of same type
	 * @return boolean indicating if update was successfull
	 */
	public static <I> boolean updateWith(ProxyMethodHandler<I> source, I obj) {
		Merge merge = new Merge();
		if (!updateWith(source, obj, merge)) {
			return false;
		}
		updateReferences(source, merge, Collections.newSetFromMap(new IdentityHashMap<>()));
		return true;
	}

	/** One correspondence per object, by identity. Following a cycle must never replace a previous match. */
	private static class Merge {
		private final Map<Object, Object> parsed = new IdentityHashMap<>();
		private final Map<Object, Object> edited = new IdentityHashMap<>();
	}

	private static <I> boolean updateWith(ProxyMethodHandler<I> source, I obj, Merge merge) {

		if (DEBUG)
			System.out.println(">>>>>>> updateWith() between " + source.getObject() + " and " + obj);

		if (source.getObject() == obj) {
			return true;
		}
		if (obj == null) {
			return false;
		}
		ProxyMethodHandler<?> oppositeObjectHandler = source.getModelFactory().getHandler(obj);
		if (oppositeObjectHandler == null) {
			// Other object is not handled by the same factory
			return false;
		}
		if (source.getModelEntity() != oppositeObjectHandler.getModelEntity()) {
			return false;
		}

		if (merge.parsed.containsKey(source.getObject()) || merge.edited.containsKey(obj)) {
			return merge.parsed.get(source.getObject()) == obj;
		}
		merge.parsed.put(source.getObject(), obj);
		merge.edited.put(obj, source.getObject());

		Iterator<ModelProperty<? super I>> properties;
		try {
			properties = source.getModelEntity().getProperties();
		} catch (ModelDefinitionException e) {
			return false;
		}

		while (properties.hasNext()) {
			ModelProperty p = properties.next();

			/* if (p.getPropertyIdentifier().equals("flexoConcepts")) {
				DEBUG = true;
			}
			else {
				DEBUG = false;
			} */

			if (!p.isDerived()) {

				if (DEBUG)
					System.out.println(" > " + p.getPropertyIdentifier());

				switch (p.getCardinality()) {
					case SINGLE:
						// A reference may point to a later list element. Resolve it once all matches are known.
						if (p.getUpdater() == null && p.isSingleReference()) {
							break;
						}
						Object singleValue = source.invokeGetter(p);
						Object oppositeValue = oppositeObjectHandler.invokeGetter(p);
						if (singleValue == oppositeValue) {
							break;
						}
						if (p.getUpdater() != null) {
							if (!isEqual(singleValue, oppositeValue)) {
								source.invokeUpdater(p, oppositeValue);
							}
						}
						else if (p.getAccessedEntity() != null && singleValue instanceof AccessibleProxyObject
								&& oppositeValue != null && PamelaProxies.isProxy(singleValue)) {
							// Even equal contained objects must be mapped: a reference may designate either one.
							ProxyMethodHandler<Object> valueHandler = source.getModelFactory().getHandler(singleValue);
							if (valueHandler == null || compareIdentifiers(singleValue, oppositeValue) == Identity.DISTINCT
									|| !updateWith(valueHandler, oppositeValue, merge)) {
								source.invokeSetter(p, oppositeValue);
							}
						}
						else if (p.getSetterMethod() != null && !isEqual(singleValue, oppositeValue)) {
							source.invokeSetter(p, oppositeValue);
						}
						break;
					case LIST:
						// Only owners establish matches. A list of links may point to objects matched later.
						if (p.isReferenceList()) {
							break;
						}
						List<Object> vList = (List<Object>) source.invokeGetter(p);
						List<Object> values = vList != null ? new ArrayList<>(vList) : new ArrayList<>();// invokeGetterForListCardinality(p);
						List<Object> oList = (List<Object>) oppositeObjectHandler.invokeGetter(p);
						List<Object> oppositeValues = oList != null ? new ArrayList<>(oList) : new ArrayList<>(); // invokeGetterForListCardinality(p);
						ListMatching matching = match(source, values, oppositeValues);
						// What the list must hold at the end, in that order
						Object[] expectedValues = new Object[oppositeValues.size()];
						if (DEBUG) {
							System.out.println(
									"Property " + p.getPropertyIdentifier() + " values=" + values + " oppositeValues=" + oppositeValues);
							System.out.println("Property " + p.getPropertyIdentifier() + " : matching=" + matching);
						}
						for (Matched m : matching.matchedList) {
							// System.out.println("match " + m.idx1 + " with " + m.idx2);
							Object o1 = values.get(m.idx1);
							Object o2 = oppositeValues.get(m.idx2);
							if (o1 instanceof AccessibleProxyObject) {
								ProxyMethodHandler<Object> valueHandler = source.getModelFactory().getHandler(o1);
								// No handler for a plain Java object matched by equality (PAMELA-D-15).
								if (valueHandler != null) {
									updateWith(valueHandler, o2, merge);
								}
							}
							expectedValues[m.idx2] = o1;
						}
						// Do it in reverse order to avoid IndexOutOfBoundException !!!
						for (int i = matching.removed.size() - 1; i >= 0; i--) {
							Removed r = matching.removed.get(i);
							Object removedObject = values.get(r.removedIndex);
							source.invokeRemover(p, removedObject);
						}

						// Do it in reverse order too, to keep original order in the case of multiple adds
						for (int i = matching.added.size() - 1; i >= 0; i--) {
							Added a = matching.added.get(i);
							Object addedObject = oppositeValues.get(a.originalIndex);
							if (DEBUG)
								System.out.println("Add in " + source.getObject() + " : " + addedObject);
							source.invokeAdder(p, addedObject);
							expectedValues[a.originalIndex] = addedObject;
						}
						reorder(source, p, expectedValues);

						break;
					default:
						break;
				}
			}

		}

		return true;
	}

	/** Redirect references on matched objects and repair back-links on newly adopted objects. */
	private static <I> void updateReferences(ProxyMethodHandler<I> objectHandler, Merge merge, Set<Object> processedObjects) {
		if (objectHandler == null || !processedObjects.add(objectHandler.getObject())) {
			return;
		}
		ProxyMethodHandler<I> parsed = PamelaProxies.handlerOf(merge.parsed.get(objectHandler.getObject()));

		if (DEBUG)
			System.out.println(">>>>>>> updateReferences() for " + objectHandler.getObject());

		Iterator<ModelProperty<? super I>> properties;
		try {
			properties = objectHandler.getModelEntity().getProperties();
		} catch (ModelDefinitionException e) {
			return;
		}

		while (properties.hasNext()) {
			ModelProperty p = properties.next();

			// When this property has inverse property, guarantee that this operation will be only one-way performed
			if (!p.isDerived()) {

				// if (DEBUG)
				// System.out.println(" > " + p.getPropertyIdentifier());

				switch (p.getCardinality()) {
					case SINGLE:
						Object current = objectHandler.invokeGetter(p);
						boolean deferred = parsed != null && p.getUpdater() == null && p.isSingleReference();
						Object target = deferred ? parsed.invokeGetter(p) : current;
						Object resolved = merge.edited.getOrDefault(target, target);
						if (resolved != current && p.getSetterMethod() != null) {
							objectHandler.invokeSetter(p, resolved);
						}
						// Matched targets are visited through their owner. Leave unchanged external references alone.
						if (resolved == target && (!deferred || target != current) && target instanceof AccessibleProxyObject) {
							updateReferences(objectHandler.getModelFactory().getHandler(target), merge, processedObjects);
						}
						break;

					case LIST:
						if (p.isReferenceList()) {
							updateReferenceList(objectHandler, parsed, p, merge, processedObjects);
							break;
						}
						List<Object> values = (List<Object>) objectHandler.invokeGetter(p);
						if (values != null) {
							for (Object value : new ArrayList<>(values)) {
								Object referenceObject = merge.edited.get(value);
								if (referenceObject != null) {
									// We replace this value with the right reference object at right index
									int initialIndex = values.indexOf(value);
									objectHandler.invokeRemover(p, value);
									objectHandler.invokeAdder(p, referenceObject);
									objectHandler.invokeReindexer(p, referenceObject, initialIndex);
								}
								else if (value instanceof AccessibleProxyObject) {
									updateReferences(objectHandler.getModelFactory().getHandler(value), merge, processedObjects);
								}
							}
						}
				}
			}
		}

	}

	/** Resolve the whole list before changing it: replacing one link at a time can lose the other end of a swap. */
	private static <I> void updateReferenceList(ProxyMethodHandler<I> owner, ProxyMethodHandler<I> parsed, ModelProperty<? super I> property,
			Merge merge, Set<Object> processed) {
		List<?> current = new ArrayList<>(currentValues(owner, property));
		// An adopted object already carries the links of the new version, including possible back-links.
		List<?> targets = parsed != null ? currentValues(parsed, property) : current;
		List<Object> expected = new ArrayList<>(targets.size());
		for (Object target : targets) {
			expected.add(merge.edited.getOrDefault(target, target));
		}

		boolean changed = !sameReferences(current, expected);
		if (!changed && parsed != null) {
			return;
		}
		Set<Object> previous = Collections.newSetFromMap(new IdentityHashMap<>());
		previous.addAll(current);
		if (changed) {
			if (property.getUpdater() != null) {
				owner.invokeUpdater(property, expected);
			}
			else {
				applyLinks(owner, property, current, previous, expected);
			}
		}
		for (Object value : expected) {
			// Visit new, unmapped targets to repair cycles. Matched objects are visited through their owner.
			if (!merge.parsed.containsKey(value) && (parsed == null || !previous.contains(value))) {
				updateReferences(PamelaProxies.handlerOf(value), merge, processed);
			}
		}
	}

	private static <I> void applyLinks(ProxyMethodHandler<I> owner, ModelProperty<? super I> property, List<?> current,
			Set<Object> previous, List<Object> expected) {
		Set<Object> wanted = Collections.newSetFromMap(new IdentityHashMap<>());
		wanted.addAll(expected);
		// The reindexer takes a value, so it cannot address a particular occurrence of a repeated link.
		boolean repeated = previous.size() != current.size() || wanted.size() != expected.size();
		for (Object value : current) {
			if (repeated || !wanted.contains(value)) {
				owner.invokeRemover(property, value);
			}
		}
		for (Object value : expected) {
			if (repeated || !previous.contains(value)) {
				owner.invokeAdder(property, value);
			}
		}
		if (!repeated) {
			reorder(owner, property, expected.toArray());
		}
	}

	private static boolean sameReferences(List<?> current, List<?> expected) {
		if (current.size() != expected.size()) {
			return false;
		}
		for (int i = 0; i < current.size(); i++) {
			if (current.get(i) != expected.get(i)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Two objects are versions of the same one when they are at least as alike as different. In doubt they are not: an object is replaced
	 * rather than taken for another one
	 */
	private static final double DISTANCE_THRESHOLD = 0.5;

	/**
	 * Compute the matching between two lists of objects to be merged: the optimal one, completed with the objects whose place tells that they
	 * are the same.
	 * 
	 * @param l1
	 * @param l2
	 * @return
	 */
	private static ListMatching match(ProxyMethodHandler<?> source, List<Object> l1, List<Object> l2) {
		int[] assignment = computeOptimalAssignment(source, l1, l2, new HashMap<>(), new Comparison());
		return new ListMatching(matchByPosition(l1, l2, assignment), l2.size());
	}

	/**
	 * Compute optimal matching between two lists of objects.<br>
	 * 
	 * Two objects may be matched when they have exactly the same type, no different identifiers, and when their distance is not over a
	 * threshold. Among all the possible matchings, the one whose total distance is minimal is retained, a pair left unmatched counting for
	 * the threshold: taking the closest objects first would sometimes match an object with a neighbour which is much alike, and leave its
	 * own new version to another one (PAMELA-D-18). No property is privileged: a renamed object is recognized by its other properties, a
	 * moved one wherever it is. The order of the objects only decides between matchings of equal distance. An object that is in both lists is
	 * always matched with itself.
	 * 
	 * @return for each object of the first list, the index of the matched one in the second list, or -1
	 */
	private static int[] computeOptimalAssignment(ProxyMethodHandler<?> source, List<Object> l1, List<Object> l2,
			Map<Object, Object> visitedObjects, Comparison comparison) {
		int size = Math.max(l1.size(), l2.size());
		double[][] gains = new double[l1.size()][l2.size()];
		double[][] preferences = new double[l1.size()][l2.size()];
		for (int i = 0; i < l1.size(); i++) {
			for (int j = 0; j < l2.size(); j++) {
				gains[i][j] = OptimalAssignment.FORBIDDEN;
				Identity identity = isMatchable(source, l1.get(i), l2.get(j)) ? compareIdentifiers(l1.get(i), l2.get(j)) : Identity.DISTINCT;
				if (identity != Identity.DISTINCT) {
					// Each pair is compared from the same visited objects, whatever the pairs compared before
					double distance = getDistanceBetweenValues(source, l1.get(i), l2.get(j), new HashMap<>(visitedObjects), comparison);
					if (l1.get(i) == l2.get(j) && l1.get(i) instanceof AccessibleProxyObject) {
						// The object itself, which both versions refer to: more than all the pairs of same identifiers together
						gains[i][j] = (size + 1.0) * (size + 1.0);
					}
					else if (identity == Identity.SAME) {
						// More than all the other gains together. The distance decides between objects that share their identifier
						gains[i][j] = size + 1 - distance;
					}
					else if (distance <= DISTANCE_THRESHOLD) {
						gains[i][j] = DISTANCE_THRESHOLD - distance;
					}
					// The square makes two crossed objects weigh more than two objects shifted by an insertion
					double shift = (double) (i - j) / size;
					preferences[i][j] = 1 - shift * shift;
				}
			}
		}
		return OptimalAssignment.compute(gains, preferences, l2.size());
	}

	/**
	 * Complete a matching with objects whose distance is over the threshold, but whose place tells what they are: between the same matched
	 * neighbours, an object differs from a new one by only one property, and no other object does. A small object is concerned, such as an
	 * empty one which is renamed: a single difference is most of its contents.
	 */
	private static int[] matchByPosition(List<Object> l1, List<Object> l2, int[] assignment) {
		int[] returned = assignment.clone();
		int start1 = 0, start2 = 0;
		for (int i = 0; i <= assignment.length; i++) {
			if (i == assignment.length || assignment[i] != -1) {
				// The objects between two matched neighbours, or between one of them and the end of the list
				int end2 = i == assignment.length ? l2.size() : assignment[i];
				if (start1 < i && start2 < end2 && Arrays.stream(assignment).noneMatch(new Range(start2, end2)::contains)) {
					matchByPosition(l1, new Range(start1, i), l2, new Range(start2, end2), returned);
				}
				start1 = i + 1;
				start2 = end2 + 1;
			}
		}
		return returned;
	}

	private static void matchByPosition(List<Object> l1, Range range1, List<Object> l2, Range range2, int[] assignment) {
		int[] candidates1 = new int[range1.end - range1.start];
		int[] candidates2 = new int[range2.end - range2.start];
		int[] candidate = new int[candidates1.length];
		for (int i = 0; i < candidates1.length; i++) {
			for (int j = 0; j < candidates2.length; j++) {
				if (hasOnlyOneDifference(l1.get(range1.start + i), l2.get(range2.start + j))) {
					candidates1[i]++;
					candidates2[j]++;
					candidate[i] = j;
				}
			}
		}
		for (int i = 0; i < candidates1.length; i++) {
			if (candidates1[i] == 1 && candidates2[candidate[i]] == 1) {
				assignment[range1.start + i] = range2.start + candidate[i];
			}
		}
	}

	private static boolean hasOnlyOneDifference(Object o1, Object o2) {
		ProxyMethodHandler<Object> h1 = PamelaProxies.handlerOf(o1);
		ProxyMethodHandler<Object> h2 = PamelaProxies.handlerOf(o2);
		if (h1 == null || h2 == null || h1.getModelEntity() != h2.getModelEntity() || compareIdentifiers(o1, o2) == Identity.DISTINCT) {
			return false;
		}
		int differences = 0;
		try {
			Iterator<ModelProperty<? super Object>> properties = h1.getModelEntity().getProperties();
			while (properties.hasNext() && differences < 2) {
				ModelProperty<? super Object> property = properties.next();
				if (property.isRelevantForDistanceComputation()) {
					Object value1 = h1.invokeGetter(property);
					Object value2 = h2.invokeGetter(property);
					if (!(isUnset(property, value1) && isUnset(property, value2)) && !isEqualForDistance(value1, value2)
							&& !isEqualAsString(h1, property, value1, value2)) {
						differences++;
					}
				}
			}
		} catch (ModelDefinitionException e) {
			return false;
		}
		return differences == 1;
	}

	/** As equalsObject() does: two values may be the same one in two versions without being equal, such as a type */
	private static boolean isEqualAsString(ProxyMethodHandler<?> handler, ModelProperty<?> property, Object value1, Object value2) {
		if (!property.isStringConvertable() || value1 == null || value2 == null) {
			return false;
		}
		try {
			String string1 = handler.getModelFactory().getStringEncoder().toString(value1);
			return string1 != null && string1.equals(handler.getModelFactory().getStringEncoder().toString(value2));
		} catch (InvalidDataException e) {
			return false;
		}
	}

	/** Some consecutive indexes of a list */
	private static class Range {
		private final int start;
		private final int end;

		private Range(int start, int end) {
			this.start = start;
			this.end = end;
		}

		private boolean contains(int index) {
			return start <= index && index < end;
		}
	}

	/** What the identifiers of two objects tell, see {@link Getter#isIdentifier()} */
	private enum Identity {
		SAME, DISTINCT, UNKNOWN
	}

	private static Identity compareIdentifiers(Object o1, Object o2) {
		ProxyMethodHandler<Object> h1 = PamelaProxies.handlerOf(o1);
		ProxyMethodHandler<Object> h2 = PamelaProxies.handlerOf(o2);
		if (h1 == null || h2 == null || h1.getModelEntity() != h2.getModelEntity()) {
			return Identity.UNKNOWN;
		}
		Identity returned = Identity.UNKNOWN;
		try {
			Iterator<ModelProperty<? super Object>> properties = h1.getModelEntity().getProperties();
			while (properties.hasNext()) {
				ModelProperty<? super Object> property = properties.next();
				if (property.isIdentifier()) {
					Object value1 = h1.invokeGetter(property);
					Object value2 = h2.invokeGetter(property);
					if (isUnset(property, value1) || isUnset(property, value2)) {
						return Identity.UNKNOWN;
					}
					if (!isEqual(value1, value2)) {
						returned = Identity.DISTINCT;
					}
					else if (returned == Identity.UNKNOWN) {
						returned = Identity.SAME;
					}
				}
			}
		} catch (ModelDefinitionException e) {
			return Identity.UNKNOWN;
		}
		return returned;
	}

	/** A value that nobody gave: null, an empty list, a binding without expression, or the default value of the property */
	private static boolean isUnset(ModelProperty<?> property, Object value) {
		if (value == null) {
			return true;
		}
		if (value instanceof List) {
			return ((List<?>) value).isEmpty();
		}
		if (value instanceof DataBinding) {
			return !((DataBinding<?>) value).isSet();
		}
		String defaultValue = property.getGetter().defaultValue();
		return !defaultValue.equals(Getter.UNDEFINED) && !(value instanceof AccessibleProxyObject) && defaultValue.equals(value.toString());
	}

	/** Equality without the properties that the distance ignores: two versions of an object would never be equal */
	private static boolean isEqualForDistance(Object value1, Object value2) {
		if (value1 instanceof List && value2 instanceof List) {
			List<?> list1 = (List<?>) value1, list2 = (List<?>) value2;
			if (list1.size() != list2.size()) {
				return false;
			}
			for (int i = 0; i < list1.size(); i++) {
				if (!isEqualForDistance(list1.get(i), list2.get(i))) {
					return false;
				}
			}
			return true;
		}
		ProxyMethodHandler<Object> handler = PamelaProxies.handlerOf(value1);
		if (handler != null && PamelaProxies.isProxy(value2)) {
			return handler.getObjectGraphHandler().equalsObject(value2, property -> property.getDistanceWeight() != 0);
		}
		return isEqual(value1, value2);
	}

	/** Matching is possible only between objects of exact same type (two plain Java objects match when they are equal) */
	private static boolean isMatchable(ProxyMethodHandler<?> source, Object o1, Object o2) {
		if (!(o1 instanceof AccessibleProxyObject && o2 instanceof AccessibleProxyObject)) {
			return false;
		}
		ProxyMethodHandler<?> h1 = source.getModelFactory().getHandler(o1);
		ProxyMethodHandler<?> h2 = source.getModelFactory().getHandler(o2);
		return h1 == null ? h2 == null : h2 != null && h1.getModelEntity() == h2.getModelEntity();
	}

	/**
	 * Put the values of a list in the expected order, once objects have been removed and added (PAMELA-D-17), moving as few objects as
	 * possible: the longest sequence of objects already in the right order is left as it is.
	 * 
	 * @param expectedValues
	 *            the values in the expected order; those that the list does not hold are ignored
	 */
	private static <I> void reorder(ProxyMethodHandler<I> source, ModelProperty<? super I> property, Object[] expectedValues) {
		List<?> initialValues = currentValues(source, property);
		List<Object> toPlace = new ArrayList<>();
		List<Integer> positions = new ArrayList<>();
		for (Object value : expectedValues) {
			int position = indexOf(initialValues, value);
			if (position != -1 && !positions.contains(position)) {
				toPlace.add(value);
				positions.add(position);
			}
		}
		Set<Integer> wellOrdered = longestIncreasingSubsequence(positions);
		for (int i = 0; i < toPlace.size(); i++) {
			if (!wellOrdered.contains(i)) {
				// Just after the previous one, which is already at its place
				List<?> values = currentValues(source, property);
				int current = indexOf(values, toPlace.get(i));
				int previous = i > 0 ? indexOf(values, toPlace.get(i - 1)) : -1;
				int index = current < previous ? previous : previous + 1;
				if (index != current) {
					source.invokeReindexer(property, toPlace.get(i), index);
				}
			}
		}
	}

	private static <I> List<?> currentValues(ProxyMethodHandler<I> source, ModelProperty<? super I> property) {
		List<?> returned = (List<?>) source.invokeGetter(property);
		return returned != null ? returned : new ArrayList<>();
	}

	/** Index of that very object: another one may be equal to it */
	private static int indexOf(List<?> list, Object value) {
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i) == value) {
				return i;
			}
		}
		return -1;
	}

	/** @return the indexes, in supplied list, of the values of one of its longest increasing subsequences */
	private static Set<Integer> longestIncreasingSubsequence(List<Integer> values) {
		int[] length = new int[values.size()];
		int[] previous = new int[values.size()];
		int last = -1;
		for (int i = 0; i < values.size(); i++) {
			length[i] = 1;
			previous[i] = -1;
			for (int j = 0; j < i; j++) {
				if (values.get(j) < values.get(i) && length[j] + 1 > length[i]) {
					length[i] = length[j] + 1;
					previous[i] = j;
				}
			}
			if (last == -1 || length[i] > length[last]) {
				last = i;
			}
		}
		Set<Integer> returned = new HashSet<>();
		for (int i = last; i != -1; i = previous[i]) {
			returned.add(i);
		}
		return returned;
	}

	private static double getDistanceBetweenValues(ProxyMethodHandler<?> source, Object v1, Object v2, Map<Object, Object> visitedObjects,
			Comparison comparison) {
		if (v1 == null) {
			return (v2 == null ? 0.0 : 1.0);
		}
		if (v2 == null) {
			return (v1 == null ? 0.0 : 1.0);
		}
		if (v1 == v2) {
			return 0;
		}
		if (v1.equals(v2)) {
			return 0;
		}
		if (TypeUtils.isPrimitive(v1.getClass()) || v1 instanceof String) {
			String s1 = v1.toString();
			String s2 = v2.toString();
			return (double) StringUtils.levenshteinDistance(s1, s2) / (double) Math.max(s1.length(), s2.length());
		}
		if (v1 instanceof AccessibleProxyObject && v2 instanceof AccessibleProxyObject) {
			ProxyMethodHandler<?> handler = source.getModelFactory().getHandler(v1);
			// System.out.println("Distance between " + handler.getObject() + " and " + v2 + " visited=" + visitedObjects);
			if (handler == null) {
				// A plain Java object, not a PAMELA instance: it has no property to compare, and it is not equal to the other one (PAMELA-D-15)
				return 1.0;
			}
			ComparedPair pair = new ComparedPair(v1, v2);
			Double knownDistance = comparison.distances.get(pair);
			if (knownDistance != null) {
				return knownDistance;
			}
			if (!comparison.inProgress.add(pair)) {
				// Cycle detected, don't go further: no difference found on that path
				return 0.0;
			}
			try {
				double distance = getDistance(handler, v2, visitedObjects, comparison);
				comparison.distances.put(pair, distance);
				return distance;
			} finally {
				comparison.inProgress.remove(pair);
			}
		}
		return 1.0;
	}

	/**
	 * Compute the distance (double value between 0.0 and 1.0) between this object and an opposite object (which must be of right type!) If
	 * two objects are equals, return 0. If two objects are totally different, return 1.
	 * 
	 * @param factory
	 * @param o1
	 * @param o2
	 * @return
	 */
	public static double getDistance(PamelaModelFactory factory, Object o1, Object o2) {
		return getDistance(factory.getHandler(o1), o2);
	}

	public static boolean DEBUG = false;

	/**
	 * Compute the distance (double value between 0.0 and 1.0) between this object and an opposite object (which must be of right type!) If
	 * two objects are equals, return 0. If two objects are totally different, return 1.
	 * 
	 * @param object
	 * @return
	 */
	public static <I> double getDistance(ProxyMethodHandler<I> source, Object obj) {
		return getDistance(source, obj, new HashMap<>(), new Comparison());
	}

	/**
	 * Compute the distance (double value between 0.0 and 1.0) between this object and an opposite object (which must be of right type!) If
	 * two objects are equals, return 0. If two objects are totally different, return 1.
	 * 
	 * @param object
	 * @return
	 */
	private static <I> double getDistance(ProxyMethodHandler<I> source, Object obj, Map visitedObjects, Comparison comparison) {
		if (source.getObject() == obj) {
			return 0.0;
		}
		if (obj == null) {
			return 1.0;
		}

		visitedObjects.put(source.getObject(), obj);

		// System.out.println("visitedObjects=" + visitedObjects);

		ProxyMethodHandler oppositeObjectHandler = source.getModelFactory().getHandler(obj);
		if (oppositeObjectHandler == null) {
			// Other object is not handled by the same factory
			return 1.0;
		}
		if (source.getModelEntity() != oppositeObjectHandler.getModelEntity()) {
			return 1.0;
		}

		Iterator<ModelProperty<? super I>> properties;
		try {
			properties = source.getModelEntity().getProperties();
		} catch (ModelDefinitionException e) {
			return 1.0;
		}

		double distance = 0.0;
		double totalPonderation = 0.0;

		while (properties.hasNext()) {
			ModelProperty p = properties.next();

			if (p.isRelevantForDistanceComputation()) {

				double propertyPonderation = 1.0;

				switch (p.getCardinality()) {
					case SINGLE:
						Object singleValue = source.invokeGetter(p);
						Object oppositeValue = oppositeObjectHandler.invokeGetter(p);
						propertyPonderation = getPropertyPonderation(p);

						if (DEBUG) {
							System.out.println("SINGLE Property " + p.getPropertyIdentifier() + " ponderation=" + propertyPonderation);
						}

						if (isUnset(p, singleValue) && isUnset(p, oppositeValue)) {
							// Values that nobody gave are ignored and not taken under account
						}
						else if ((visitedObjects.containsKey(singleValue) && visitedObjects.get(singleValue) == oppositeValue)
								|| comparison.isInProgress(singleValue, oppositeValue)) {
							// Cycle detected, don't go further
						}
						else {
							totalPonderation += propertyPonderation;
							if (!isEqualForDistance(singleValue, oppositeValue)) {
								double valueDistance = getDistanceBetweenValues(source, singleValue, oppositeValue, visitedObjects,
											comparison);
								distance = distance + valueDistance * propertyPonderation;
								// System.out.println("Property " + p.getPropertyIdentifier() + " distance=" + valueDistance + "
								// ponderation="
								// + propertyPonderation);
							}
							else {
								// System.out.println(
								// "Property " + p.getPropertyIdentifier() + " distance=0.0" + " ponderation=" + propertyPonderation);
							}
						}
						break;
					case LIST:
						List<Object> values = (List<Object>) source.invokeGetter(p); // invokeGetterForListCardinality(p);
						List<Object> oppositeValues = (List<Object>) oppositeObjectHandler.invokeGetter(p); // .invokeGetterForListCardinality(p);
						propertyPonderation = Math.max(values != null ? values.size() : 0,
								oppositeValues != null ? oppositeValues.size() : 0);
						if (p.getDistanceWeight() != Getter.COMPUTED_WEIGHT) {
							propertyPonderation *= p.getDistanceWeight();
						}

						if (DEBUG) {
							System.out.println("MULTIPLE Property " + p.getPropertyIdentifier() + " ponderation=" + propertyPonderation);
						}

						boolean allVisited = values != null && !values.isEmpty();
						if (values != null) {
							for (Object v : values) {
								if (!visitedObjects.containsKey(v)) {
									allVisited = false;
								}
							}
						}
						if (allVisited) {
							// Ignore this because we have visited all the values
						}
						else {
							if ((values != null && values.size() > 0) || (oppositeValues != null && oppositeValues.size() > 0)) {
								totalPonderation += propertyPonderation;
								if (!isEqualForDistance(values, oppositeValues)) {
									double valueDistance = getDistanceBetweenListValues(source, values, oppositeValues, visitedObjects,
												comparison);
									distance = distance + valueDistance * propertyPonderation;
									// System.out.println("Property " + p.getPropertyIdentifier() + " distance=" + valueDistance + "
									// ponderation="
									// + propertyPonderation);
								}
								else {
									// System.out.println(
									// "Property " + p.getPropertyIdentifier() + " distance=0.0" + " ponderation=" + propertyPonderation);
								}
							}
							else {
								// null values are ignored and not taken under account
							}
						}
						break;
					default:
						break;
				}
			}
		}

		if (totalPonderation > 0) {
			return distance / totalPonderation;
		}

		return 0.0;
	}

	private static double getPropertyPonderation(ModelProperty<?> p) {
		if (p.getDistanceWeight() != Getter.COMPUTED_WEIGHT) {
			return p.getDistanceWeight();
		}
		double propertyPonderation = 1.0;
		if (TypeUtils.isPrimitive(p.getType()) || p.getType().equals(String.class) || p.isStringConvertable()) {
			propertyPonderation = 1.0;
		}
		if (p.getAccessedEntity() != null) {
			propertyPonderation = p.getAccessedEntity().getPropertiesSize();
		}
		// System.out.println("Ponderation for property: " + p.getPropertyIdentifier() + " " + propertyPonderation);
		return propertyPonderation;
	}

	private static double getDistanceBetweenListValues(ProxyMethodHandler<?> source, List<Object> l1, List<Object> l2,
			Map<Object, Object> visitedObjects, Comparison comparison) {
		if (l1 == null) {
			return (l2 == null ? 0.0 : 1.0);
		}
		if (l2 == null) {
			return (l1 == null ? 0.0 : 1.0);
		}
		if (l1 == l2) {
			return 0;
		}
		if (l1.equals(l2)) {
			return 0;
		}
		// System.out.println("On matche " + l1 + " et " + l2 + " visited:" + visitedObjects);
		// ListMatching matching = match(source, l1, l2);
		ListMatching matching = new ListMatching(computeOptimalAssignment(source, l1, l2, visitedObjects, comparison), l2.size());
		// System.out.println("Matching=" + matching);
		double total = matching.added.size() + matching.removed.size() + matching.matchedList.size();
		double score = matching.added.size() + matching.removed.size();
		for (Matched m : matching.matchedList) {
			Object o1 = l1.get(m.idx1);
			Object o2 = l2.get(m.idx2);
			if (visitedObjects.get(o1) == o2) {
				// Cycle detected, don't go further
			}
			else {
				score += getDistanceBetweenValues(source, o1, o2, visitedObjects, comparison);
			}
		}
		return score / total;
	}

	protected static boolean isEqual(Object oldValue, Object newValue) {
		return IProxyMethodHandler.isEqual(oldValue, newValue);

	}

	/**
	 * What is known of the pairs of objects met while two lists, or two objects, are compared (PAMELA-D-14).<br>
	 * The graph is compared as it is reached from many paths: a pair has its distance computed once, and a pair met again while its own
	 * distance is being computed is a cycle. The visited objects do not tell it: they only hold the last object each one was compared to.
	 * <br>
	 * Lives as long as the comparison, during which the objects do not change.
	 */
	private static class Comparison {
		private final Map<ComparedPair, Double> distances = new HashMap<>();
		private final Set<ComparedPair> inProgress = new HashSet<>();

		private boolean isInProgress(Object o1, Object o2) {
			return o1 != null && o2 != null && inProgress.contains(new ComparedPair(o1, o2));
		}
	}

	/** Two objects compared to each other, by identity: equals() may be redefined by the model */
	private static class ComparedPair {
		private final Object o1;
		private final Object o2;

		private ComparedPair(Object o1, Object o2) {
			this.o1 = o1;
			this.o2 = o2;
		}

		@Override
		public int hashCode() {
			return 31 * System.identityHashCode(o1) + System.identityHashCode(o2);
		}

		@Override
		public boolean equals(Object obj) {
			return obj instanceof ComparedPair && ((ComparedPair) obj).o1 == o1 && ((ComparedPair) obj).o2 == o2;
		}
	}

	static class Matched {
		int idx1 = -1;
		int idx2 = -1;

		public Matched(int idx1, int idx2) {
			super();
			this.idx1 = idx1;
			this.idx2 = idx2;
		}

		@Override
		public String toString() {
			return "Matched(" + idx1 + "," + idx2 + ")";
		}
	}

	static class Added {
		// Index of object in new list
		int originalIndex = -1;

		public Added(int originalIndex) {
			super();
			this.originalIndex = originalIndex;
		}

		@Override
		public String toString() {
			return "Added(" + originalIndex + ")";
		}
	}

	static class Removed {
		// Index of object in initial list
		int removedIndex = -1;

		public Removed(int removedIndex) {
			super();
			this.removedIndex = removedIndex;
		}

		@Override
		public String toString() {
			return "Removed(" + removedIndex + ")";
		}
	}

	static class ListMatching {
		List<Removed> removed = new ArrayList<>();
		List<Added> added = new ArrayList<>();
		List<Matched> matchedList = new ArrayList<>();

		/**
		 * @param assignment
		 *            for each object of the first list, the index of the matched one in the second list, or -1
		 * @param size2
		 *            size of the second list
		 */
		ListMatching(int[] assignment, int size2) {
			Set<Integer> matchedIndexes = new HashSet<>();
			for (int i = 0; i < assignment.length; i++) {
				if (assignment[i] != -1) {
					matchedList.add(new Matched(i, assignment[i]));
					matchedIndexes.add(assignment[i]);
				}
				else {
					removed.add(new Removed(i));
				}
			}
			for (int j = size2 - 1; j >= 0; j--) {
				if (!matchedIndexes.contains(j)) {
					added.add(new Added(j));
				}
			}
		}

		@Override
		public String toString() {
			StringBuffer sb = new StringBuffer();
			sb.append("Matched:" + matchedList);
			sb.append(" Added:" + added);
			sb.append(" Removed:" + removed);
			return sb.toString();
		}
	}

	// Kept for history (remove this later)
	/**
	 * Internally called to rebuild outside references after an updateWith() process
	 * 
	 * Behind this idea, we may have added to existing graph of objects some other objects, potentially referencing objects outside scope of
	 * initial object graphs, but reflecting same objects. The goal of that method is to replace those outside reference with objects of
	 * local scope.
	 * 
	 * @param <I>
	 *            type of object beeing handled
	 * @param mappedObjects
	 *            bi-directional map storing mapped objects
	 * @param objectHandler
	 *            handler of object beeing declared as outside graph of objects
	 */
	/*private static <I> void rebindOutsideReferences(BiMap<Object, Object> mappedObjects, ProxyMethodHandler<I> objectHandler,
			Set<Object> processedObjects) {
	
		if (objectHandler == null || processedObjects.contains(objectHandler.getObject())) {
			return;
		}
	
		processedObjects.add(objectHandler.getObject());
	
		Iterator<ModelProperty<? super I>> properties;
		try {
			properties = objectHandler.getModelEntity().getProperties();
		} catch (ModelDefinitionException e) {
			return;
		}
		while (properties.hasNext()) {
			ModelProperty p = properties.next();
			if (!p.isDerived()) {
				switch (p.getCardinality()) {
					case SINGLE:
						Object singleValue = objectHandler.invokeGetter(p);
						Object validReference = mappedObjects.inverse().get(singleValue);
						if (validReference != null) {
							objectHandler.invokeSetter(p, validReference);
						}
						else {
							if (singleValue instanceof AccessibleProxyObject) {
								// Do it recursively
								rebindOutsideReferences(mappedObjects, objectHandler.getModelFactory().getHandler(singleValue),
										processedObjects);
							}
						}
						break;
					case LIST:
						List<Object> values = (List<Object>) objectHandler.invokeGetter(p);
						for (Object value : new ArrayList<>(values)) {
							validReference = mappedObjects.inverse().get(value);
							if (validReference != null) {
								// We replace this value with the right reference object at right index
								List<Object> currentValues = (List<Object>) objectHandler.invokeGetter(p);
								int initialIndex = currentValues.indexOf(value);
								objectHandler.invokeRemover(p, value);
								objectHandler.invokeAdder(p, validReference);
								objectHandler.invokeReindexer(p, validReference, initialIndex);
								// System.out.println(
								// "Plutot que " + value + " c'est mieux de mettre " + referenceObject + " a l'index " + initialIndex);
							}
						}
	
						break;
					default:
						break;
				}
			}
		}
	}*/

}
