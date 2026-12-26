/**
 * 
 * Copyright (c) 2013-2014, Openflexo
 * Copyright (c) 2011-2012, AgileBirds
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

package org.openflexo.pamela.annotations;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.openflexo.pamela.factory.PamelaModelFactory;
import org.openflexo.pamela.factory.StringEncoder;
import org.openflexo.pamela.model.StringConverterLibrary.Converter;

/**
 * Annotation for a getter<br>
 * 
 * This annotation should be placed in a method and indicates that this method is the unique getter for implicit \emph{ModelProperty} whose
 * identifier is the declared String value.<br>
 * 
 * May also declares cardinality, enventual inverse property, default value and some other features.<br>
 * 
 * 
 * @author Guillaume
 * 
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(value = ElementType.METHOD)
public @interface Getter {

	enum Cardinality {
		SINGLE, LIST;
	}

	String UNDEFINED = "";

	/**
	 * The property identifier of this getter
	 * 
	 * @return the property identifier of this getter
	 */
	String value();

	/**
	 * The cardinality of this getter
	 * 
	 * @return the cardinality of the getter
	 */
	Cardinality cardinality() default Cardinality.SINGLE;

	/**
	 * The inverse property identifier of this getter. Depending on the cardinality of this property and its inverse, this property will be
	 * either set or added to the inverse property of this property value.
	 * 
	 * @return
	 */
	String inverse() default UNDEFINED;

	/**
	 * A string convertable value that is set by default on the property identified by this getter
	 * 
	 * @return the string converted default value.
	 */
	String defaultValue() default UNDEFINED;

	/**
	 * Indicates that the type returned by this getter can be converted to a string using a {@link Converter}. Upon
	 * serialization/deserialization, the {@link PamelaModelFactory} will provide, through its {@link StringEncoder}, an appropriate
	 * {@link Converter}. Failing to do that will result in an Exception
	 * 
	 * The default value is <code>false</code>
	 * 
	 * @return true if the type returned by this getter can be converted to a string.
	 */
	boolean isStringConvertable() default false;

	/**
	 * Indicates that the type returned by this getter should not be included in the model. This flag allows to manipulate types that are
	 * unknown to PAMELA. If set to true, PAMELA will not try to interpret those classes and will not be able to serialize them
	 * 
	 * @return true if PAMELA should not import the type of the property identified by this getter.
	 */
	boolean ignoreType() default false;

	/**
	 * Only relevant for multiple cardinality properties. When set to true, indicates that many occurences of same object might be present
	 * in the property (you can add the same object multiple times)<br>
	 * Note that the equals() semantics is used here
	 * 
	 * @return
	 */
	boolean allowsMultipleOccurences() default false;

	/**
	 * Indicates that the underlying property is derived: no need to test it for equality comparison neither for updateWith()
	 * 
	 * The default value is <code>false</code>
	 * 
	 * @return true if underlying property is derived
	 */
	boolean isDerived() default false;

	/**
	 * Indicates that the underlying property is not part of the state of the model: a cache, a link to the runtime context, a helper
	 * rebuilt on demand. A transient property is not persistent, does not mark its object modified when it changes, is ignored for
	 * equality comparison and by updateWith(), and is not cloned. It cannot carry an XML mapping ({@link XMLAttribute} /
	 * {@link XMLElement}).
	 * 
	 * The default value is <code>false</code>
	 * 
	 * @return true if underlying property is transient
	 */
	boolean isTransient() default false;

	/** Value of {@link #distanceWeight()} when it is not declared: the weight is computed */
	double COMPUTED_WEIGHT = -1;

	/**
	 * What this property weighs in the distance between two objects, by which updateWith() recognizes the objects of a list as new versions
	 * of the former ones. For a list, it is the weight of each of its elements.
	 * 
	 * With 0, the property is ignored by that distance. It suits what tells nothing about the object: a technical data that is never the
	 * same in two versions, or a value that another property already gives. Such a property is still compared by equalsObject() and updated
	 * by updateWith().
	 * 
	 * A negative or infinite weight is refused when the model is built.
	 * 
	 * By default the weight is computed: 1 for a simple value, the number of its properties for an object. As for the other attributes, a
	 * getter declared again in a sub-entity must repeat it.
	 * 
	 * @return the weight of the property, {@link #COMPUTED_WEIGHT} when it is not declared
	 */
	double distanceWeight() default COMPUTED_WEIGHT;

	/**
	 * Indicates that the underlying property (of single cardinality) identifies its object: for updateWith(), two objects with the same
	 * identifier are the same object whatever their contents, and two objects with different identifiers are never the same one. When
	 * several properties of a type are declared so, they identify the object together.
	 * 
	 * An object has no identifier when one of these properties is null or has its default value: its contents are compared.
	 * 
	 * Only a stable key suits: an object whose identifier changes is replaced. The name of an object that may be renamed is no identifier.
	 * 
	 * The default value is <code>false</code>
	 * 
	 * @return true if underlying property identifies its object
	 */
	boolean isIdentifier() default false;

	class GetterImpl implements Getter {
		private final String value;
		private final Cardinality cardinality;
		private final String inverse;
		private final String defaultValue;
		private final boolean stringConvertable;
		private final boolean ignoreType;
		private final boolean allowsMultipleOccurences;
		private final boolean isDerived;
		private final boolean isTransient;
		private final double distanceWeight;
		private final boolean isIdentifier;

		public GetterImpl(String value, Cardinality cardinality, String inverse, String defaultValue, boolean stringConvertable,
				boolean ignoreType, boolean allowsMultipleOccurences, boolean isDerived, boolean isTransient,
				double distanceWeight, boolean isIdentifier) {
			this.value = value;
			this.cardinality = cardinality;
			this.inverse = inverse;
			this.defaultValue = defaultValue;
			this.stringConvertable = stringConvertable;
			this.ignoreType = ignoreType;
			this.allowsMultipleOccurences = allowsMultipleOccurences;
			this.isDerived = isDerived;
			this.isTransient = isTransient;
			this.distanceWeight = distanceWeight;
			this.isIdentifier = isIdentifier;
		}

		@Override
		public Class<? extends Annotation> annotationType() {
			return Getter.class;
		}

		@Override
		public String value() {
			return value;
		}

		@Override
		public Cardinality cardinality() {
			return cardinality;
		}

		@Override
		public String defaultValue() {
			return defaultValue;
		}

		@Override
		public String inverse() {
			return inverse;
		}

		@Override
		public boolean isStringConvertable() {
			return stringConvertable;
		}

		@Override
		public boolean ignoreType() {
			return ignoreType;
		}

		@Override
		public boolean allowsMultipleOccurences() {
			return allowsMultipleOccurences;
		}

		@Override
		public boolean isDerived() {
			return isDerived;
		}

		@Override
		public boolean isTransient() {
			return isTransient;
		}

		@Override
		public double distanceWeight() {
			return distanceWeight;
		}

		@Override
		public boolean isIdentifier() {
			return isIdentifier;
		}
	}
}
