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

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import org.openflexo.connie.annotations.NotificationUnsafe;
import org.openflexo.toolbox.ChainedCollection;
import org.openflexo.toolbox.HasPropertyChangeSupport;
import org.openflexo.toolbox.StringUtils;

/**
 * A {@link ValidationReport} contains all issues regarding to the validation of a whole objects tree computed from a root object.<br>
 * Embedding strategy is defined according to {@link Validable.getEmbeddedValidable()} API<br>
 * A {@link ValidationReport} is obtained from {@link ValidationModel.validate(Validable)} method
 * 
 * @author sylvain
 * 
 */
public class ValidationReport implements HasPropertyChangeSupport {

	public static final String DELETED_PROPERTY = "deleted";
	public static final String REPORT_MODE_PROPERTY = "reportMode";

	public static final String VALIDATION_START = "validationStart";
	public static final String VALIDATION_END = "validationEnd";
	public static final String VALIDATION_OBJECT = "validateObject";
	public static final String OBJECT_VALIDATION_START = "objectValidation";
	public static final String VALIDATE_WITH_RULE = "validateWithRule";

	public enum ReportMode {
		ALL, ERRORS, WARNINGS;

		public String getLocalizedName() {
			return name().toLowerCase();
		}
	}

	private static final Logger logger = Logger.getLogger(ValidationReport.class.getPackage().getName());

	private final PropertyChangeSupport pcSupport;

	private final ValidationModel validationModel;

	protected ReportMode mode = ReportMode.ALL;

	private ValidationNode<?> rootNode;

	private final Map<Validable, ValidationNode<?>> nodes = new HashMap<>();

	/**
	 * Represents validation for a given {@link Validable} object
	 * 
	 * @author sylvainguerin
	 *
	 * @param <V>
	 */
	public class ValidationNode<V extends Validable> implements PropertyChangeListener {

		private final V object;

		private final List<InformationIssue<?, ? super V>> infoIssues = new ArrayList<>();
		private final List<ValidationError<?, ? super V>> errors = new ArrayList<>();
		private final List<ValidationWarning<?, ? super V>> warnings = new ArrayList<>();

		private ChainedCollection<ValidationIssue<?, ? super V>> allIssues = null;
		private ChainedCollection<ValidationError<?, ? super V>> allErrors = null;
		private ChainedCollection<ValidationWarning<?, ? super V>> allWarnings = null;
		private ChainedCollection<InformationIssue<?, ? super V>> allInfoIssues = null;

		private ValidationNode<?> parentNode;
		private final List<ValidationNode<?>> childNodes;

		public ValidationNode(V object, ValidationNode<?> parentNode) {
			this.object = object;
			this.parentNode = parentNode;
			childNodes = new ArrayList<>();
			nodes.put(object, this);
			if (object instanceof HasPropertyChangeSupport) {
				((HasPropertyChangeSupport) object).getPropertyChangeSupport().addPropertyChangeListener(this);
			}
		}

		private boolean isDeleted = false;

		public void delete() {
			if (isDeleted) {
				return;
			}
			isDeleted = true;
			if (object instanceof HasPropertyChangeSupport) {
				((HasPropertyChangeSupport) object).getPropertyChangeSupport().removePropertyChangeListener(this);
			}
			if (nodes.get(object) == this) {
				nodes.remove(object);
			}
			clear();
			for (ValidationNode<?> childNode : new ArrayList<>(childNodes)) {
				childNode.delete();
			}
			childNodes.clear();
			if (parentNode != null) {
				parentNode.childNodes.remove(this);
				parentNode.clearIssuesAfterStructuralModifications();
			}
		}

		@Override
		public void propertyChange(PropertyChangeEvent evt) {
			if (evt.getPropertyName().equals(((HasPropertyChangeSupport) object).getDeletedProperty())) {
				delete();
			}
		}

		public V getObject() {
			return object;
		}

		public List<ValidationNode<?>> getChildNodes() {
			return childNodes;
		}

		/**
		 * Apply validation on this node : first apply all relevant {@link ValidationRule}, and then do it for children<br>
		 * Note that this method should be called only the first time validation is performed on that node. When already performed, use
		 * {@link #revalidate(List)}
		 */
		private void validate(List<ValidationNode<?>> detachedNodes) {

			_performValidate();

			_updateChildren(detachedNodes);

			allIssues = null;
			allErrors = null;
			allWarnings = null;
			allInfoIssues = null;

		}

		/**
		 * Internally called to structurally update ValidationNode tree (append and/or remove children)
		 * 
		 * @return boolean indicating if some child nodes were added or removed
		 */
		private boolean _updateChildren(List<ValidationNode<?>> detachedNodes) {

			if (object == null) {
				return false;
			}

			boolean childrenWereModified = false;
			Collection<? extends Validable> embeddedValidableObjects = object.getEmbeddedValidableObjects();

			List<ValidationNode<?>> childrenToRemove = new ArrayList<>(childNodes);

			if (embeddedValidableObjects != null) {
				for (Validable embeddedValidable : new ArrayList<>(embeddedValidableObjects)) {
					ValidationNode<?> childNode = getValidationNode(embeddedValidable);
					if (childNode == null) {
						// System.out.println("Validate " + embeddedValidable + " in " + object);
						childNode = new ValidationNode<>(embeddedValidable, this);
						childNodes.add(childNode);
						childNode.validate(detachedNodes);
						childrenWereModified = true;
					}
					else if (childNode.parentNode == this) {
						childrenToRemove.remove(childNode);
					}
					else if (canAdopt(childNode)) {
						childNode.detachFromParent();
						childNode.parentNode = this;
						childNodes.add(childNode);
						childrenWereModified = true;
					}
				}
			}

			// Keep detached subtrees in the index until the end of this pass. A later branch may adopt one.
			for (ValidationNode<?> childToRemove : childrenToRemove) {
				if (childToRemove.parentNode == this) {
					childToRemove.detachFromParent();
					detachedNodes.add(childToRemove);
					childrenWereModified = true;
				}
			}

			return childrenWereModified;
		}

		private boolean canAdopt(ValidationNode<?> childNode) {
			// Do not turn a back-reference in the model into a cycle in the validation tree.
			for (ValidationNode<?> ancestor = this; ancestor != null; ancestor = ancestor.parentNode) {
				if (ancestor == childNode) {
					return false;
				}
			}

			// For shared references, keep the old owner if its path still embeds the child.
			for (ValidationNode<?> node = childNode; node != rootNode; node = node.parentNode) {
				if (node.parentNode == null) {
					return true;
				}
				Collection<? extends Validable> siblings = node.parentNode.object.getEmbeddedValidableObjects();
				if (siblings == null || !siblings.contains(node.object)) {
					return true;
				}
			}
			return false;
		}

		private void detachFromParent() {
			if (parentNode != null) {
				ValidationNode<?> oldParent = parentNode;
				parentNode = null;
				oldParent.childNodes.remove(this);
				oldParent.clearIssuesAfterStructuralModifications();
			}
		}

		private void _performValidate() {

			if (object == null) {
				return;
			}

			ValidationRuleSet<? super V> ruleSet = getValidationModel().getRuleSet(object);

			if (logger.isLoggable(Level.FINE)) {
				logger.fine("Validating " + object.toString());
			}

			// System.out.println("Validating " + object);

			if (getValidationModel().shouldNotifyValidation(object)) {
				getValidationModel().getPropertyChangeSupport().firePropertyChange(VALIDATION_OBJECT, null, object);
			}

			if (getValidationModel().shouldNotifyValidationRules()) {
				getValidationModel().getPropertyChangeSupport().firePropertyChange(OBJECT_VALIDATION_START, 0, ruleSet.getRulesCount());
			}

			for (ValidationRule<?, ? super V> rule : ruleSet) {
				if (logger.isLoggable(Level.FINE)) {
					logger.fine("Applying rule " + rule.getRuleName() + " for " + object);
				}

				if (getValidationModel().shouldNotifyValidationRules()) {
					getValidationModel().getPropertyChangeSupport().firePropertyChange(VALIDATE_WITH_RULE, null, rule);
				}

				performRuleValidation((ValidationRule) rule);
			}

		}

		private void clear() {
			for (InformationIssue<?, ? super V> issue : new ArrayList<>(infoIssues)) {
				removeFromValidationIssues(issue);
			}
			for (ValidationError<?, ? super V> error : new ArrayList<>(errors)) {
				removeFromValidationIssues(error);
			}
			for (ValidationWarning<?, ? super V> warning : new ArrayList<>(warnings)) {
				removeFromValidationIssues(warning);
			}

			infoIssues.clear();
			errors.clear();
			warnings.clear();

			for (ValidationNode<?> childNode : childNodes) {
				childNode.clear();
			}

		}

		/**
		 * Apply validation on this node, asserting it has already been performed.<br>
		 * 
		 * First apply all relevant {@link ValidationRule}, then update the structure, and finally validate children<
		 * 
		 * @throws InterruptedException
		 */
		private void revalidate(List<ValidationNode<?>> detachedNodes) throws InterruptedException {

			clear();

			_performValidate();

			if (_updateChildren(detachedNodes)) {
				clearIssuesAfterStructuralModifications();
			}

			// Reparenting in a descendant can change this list while it is being traversed.
			for (ValidationNode<?> childNode : new ArrayList<>(childNodes)) {
				if (childNode.parentNode == this) {
					childNode.revalidate(detachedNodes);
				}
			}

			if (getObject() == getRootObject() && getAllIssues().size() == 0) {
				addToValidationIssues(new ConsistencySuccessfullyChecked<>(object, "consistency_check_ok"));
			}
		}

		private <R extends ValidationRule<R, ? super V>> ValidationIssue<R, ? super V> performRuleValidation(R rule) {
			ValidationIssue<R, ? super V> issue = null;
			try {
				issue = rule.getIsEnabled() ? rule.applyValidation(object) : null;
			} catch (Exception e) {
				logger.warning("Exception occured during validation: " + e.getMessage() + " object was " + object + " deleted="
						+ object.isDeleted());
				e.printStackTrace();
				issue = new ValidationError(rule, object, "Unexpected exception: " + e.getMessage());
			}
			if (issue != null) {
				if (logger.isLoggable(Level.FINE)) {
					logger.fine("Adding issue " + issue);
				}
				issue.setCause(rule);
				addToValidationIssues(issue);
				if (getValidationModel().fixAutomaticallyIfOneFixProposal()) {
					if (issue instanceof ProblemIssue && ((ProblemIssue<R, ? super V>) issue).getFixProposals().size() == 1) {
						if (logger.isLoggable(Level.INFO)) {
							logger.info("Fixing automatically...");
						}
						((ProblemIssue<R, ? super V>) issue).getFixProposals().get(0).apply(false);
						addToValidationIssues(new ConsistencySuccessfullyChecked<>(object, "fixed_automatically:" + " " + issue.getMessage()
								+ " : " + (((ProblemIssue<R, ? super V>) issue).getFixProposals()).get(0).getMessage()));
					}
					else if (issue instanceof CompoundIssue) {
						for (ValidationIssue<R, ? super V> containedIssue : ((CompoundIssue<R, ? super V>) issue).getContainedIssues()) {
							if (containedIssue instanceof ProblemIssue
									&& ((ProblemIssue<?, ?>) containedIssue).getFixProposals().size() == 1) {
								addToValidationIssues(containedIssue);
								if (logger.isLoggable(Level.INFO)) {
									logger.info("Fixing automatically...");
								}
								((ProblemIssue<R, ? super V>) containedIssue).getFixProposals().get(0).apply(false);
								addToValidationIssues(new ConsistencySuccessfullyChecked<>(containedIssue.getValidable(),
										"fixed_automatically:" + " " + containedIssue.getMessage() + " : "
												+ ((ProblemIssue<R, ? super V>) containedIssue).getFixProposals().get(0).getMessage()));
							}
						}
					}
				}
			}
			return issue;
		}

		public Collection<InformationIssue<?, ? super V>> getInfoIssues() {
			return infoIssues;
		}

		public Collection<ValidationError<?, ? super V>> getErrors() {
			return errors;
		}

		public Collection<ValidationWarning<?, ? super V>> getWarnings() {
			return warnings;
		}

		private void clearIssuesAfterStructuralModifications() {
			allIssues = null;
			allErrors = null;
			allWarnings = null;
			allInfoIssues = null;
			if (parentNode != null) {
				parentNode.clearIssuesAfterStructuralModifications();
			}
		}

		public Collection<ValidationIssue<?, ? super V>> getAllIssues() {
			if (allIssues == null) {
				allIssues = new ChainedCollection<>(getAllInfoIssues(), getAllErrors(), getAllWarnings());
				allIssues.setDebugName("AllIssuesFor" + object);
			}
			return allIssues;
		}

		public Collection<ValidationError<?, ? super V>> getAllErrors() {
			if (allErrors == null) {
				Collection<ValidationError<?, ? super V>>[] childErrors = new Collection[getChildNodes().size()];
				for (int i = 0; i < getChildNodes().size(); i++) {
					childErrors[i] = (Collection) getChildNodes().get(i).getAllErrors();
				}
				allErrors = new ChainedCollection<>(childErrors);
				allErrors.setDebugName("AllErrorsFor" + object);
				allErrors.add(errors);
				allIssues = null;
			}
			return allErrors;
		}

		public Collection<ValidationWarning<?, ? super V>> getAllWarnings() {
			if (allWarnings == null) {
				Collection<ValidationWarning<?, ? super V>>[] childWarnings = new Collection[getChildNodes().size()];
				for (int i = 0; i < getChildNodes().size(); i++) {
					childWarnings[i] = (Collection) getChildNodes().get(i).getAllWarnings();
				}
				allWarnings = new ChainedCollection<>(childWarnings);
				allWarnings.setDebugName("AllWarningsFor" + object);
				allWarnings.add(warnings);
				allIssues = null;
			}
			return allWarnings;
		}

		public Collection<InformationIssue<?, ? super V>> getAllInfoIssues() {
			if (allInfoIssues == null) {
				Collection<InformationIssue<?, ? super V>>[] childInfos = new Collection[getChildNodes().size()];
				for (int i = 0; i < getChildNodes().size(); i++) {
					childInfos[i] = (Collection) getChildNodes().get(i).getAllInfoIssues();
				}
				allInfoIssues = new ChainedCollection<>(childInfos);
				allInfoIssues.setDebugName("AllInfosFor" + object);
				allInfoIssues.add(infoIssues);
				allIssues = null;
			}
			return allInfoIssues;
		}

		public void addToValidationIssues(ValidationIssue<?, ? super V> issue) {
			if (issue instanceof CompoundIssue) {
				for (ValidationIssue<?, ? super V> anIssue : ((CompoundIssue<?, ? super V>) issue).getContainedIssues()) {
					addToValidationIssues(anIssue);
				}
				// Only its contained issues are registered: the compound itself never leaves the report, so it must not listen (PAMELA-D-10)
				issue.stopListening();
			}
			else {
				internallyRegisterIssue(issue);
			}
		}

		public void removeFromValidationIssues(ValidationIssue<?, ?> issue) {
			if (issue instanceof CompoundIssue) {
				for (ValidationIssue<?, ?> anIssue : ((CompoundIssue<?, ?>) issue).getContainedIssues()) {
					removeFromValidationIssues(anIssue);
				}
				issue.stopListening();
			}
			else {
				internallyUnregisterIssue(issue);
			}
		}

		private void internallyRegisterIssue(ValidationIssue<?, ? super V> issue) {
			// System.out.println("Registering in " + object + " issue > " + issue);
			issue.setValidationReport(ValidationReport.this);
			// An issue listens to its object while it is in a report (PAMELA-D-10)
			issue.startListening();
			if (issue instanceof InformationIssue) {
				infoIssues.add((InformationIssue<?, ? super V>) issue);
			}
			if (issue instanceof ValidationWarning) {
				warnings.add((ValidationWarning<?, ? super V>) issue);
			}
			if (issue instanceof ValidationError) {
				errors.add((ValidationError<?, ? super V>) issue);
			}
		}

		private void internallyUnregisterIssue(ValidationIssue<?, ?> issue) {
			issue.setValidationReport(null);
			if (issue instanceof InformationIssue) {
				infoIssues.remove(issue);
			}
			if (issue instanceof ValidationWarning) {
				warnings.remove(issue);
			}
			if (issue instanceof ValidationError) {
				errors.remove(issue);
			}
			// A removed issue stops listening to its object, but stays usable: a caller may apply its fix proposals or add it again, as
			// the FML editor does with the issues of the semantic analysis (PAMELA-D-10)
			issue.stopListening();
		}

		public String debug(int indent) {
			StringBuffer sb = new StringBuffer();
			sb.append(StringUtils.buildWhiteSpaceIndentation(indent * 2) + " > " + getErrors().size() + "/" + getWarnings().size() + "/"
					+ getInfoIssues().size() + " " + object);
			for (ValidationNode<?> child : getChildNodes()) {
				sb.append("\n" + child.debug(indent + 1));
			}
			return sb.toString();
		}

	}

	public ValidationReport(ValidationModel validationModel, Validable rootObject) {
		super();

		pcSupport = new PropertyChangeSupport(this);

		this.validationModel = validationModel;

		rootNode = new ValidationNode<>(rootObject, null);
		nodes.put(rootObject, rootNode);
		// System.out.println(">>>>>>>> START validation");
		List<ValidationNode<?>> detachedNodes = new ArrayList<>();
		try {
			rootNode.validate(detachedNodes);
		}
		finally {
			deleteDetachedNodes(detachedNodes);
		}
		// System.out.println(">>>>>>>> STOP validation");
		// System.out.println("All: " + getAllIssues().size() + " : " + getAllIssues());
		// System.out.println("Errors: " + getAllErrors().size() + " : " + getAllErrors());
		// System.out.println("Warnings: " + getAllWarnings().size() + " : " + getAllWarnings());
		// System.out.println("InfoIssues: " + getAllInfoIssues().size() + " : " + getAllInfoIssues());

		// System.out.println(rootNode.debug(0));

	}

	@Override
	public PropertyChangeSupport getPropertyChangeSupport() {
		return pcSupport;
	}

	@Override
	public String getDeletedProperty() {
		return DELETED_PROPERTY;
	}

	public ValidationNode<?> getRootNode() {
		return rootNode;
	}

	public ReportMode getReportMode() {
		return mode;
	}

	public void setReportMode(ReportMode mode) {
		if (mode != this.mode) {
			ReportMode old = this.mode;
			this.mode = mode;
			getPropertyChangeSupport().firePropertyChange(REPORT_MODE_PROPERTY, old, mode);
			getPropertyChangeSupport().firePropertyChange("filteredIssues", null, getFilteredIssues());
		}
	}

	protected <V extends Validable> ValidationNode<V> getValidationNode(V object) {
		return (ValidationNode<V>) nodes.get(object);
	}

	public void clear() {
		rootNode.clear();
	}

	/**
	 * 
	 * @param validable
	 *            the validable of which issues are to be examined
	 * @param validationReport
	 *            a ValidationReport object on which issues are appened or removed
	 * @throws InterruptedException
	 */
	public void revalidate() throws InterruptedException {

		// Gets all the objects to validate and removes duplicated objects
		Set<Validable> objectsToValidate = new LinkedHashSet<>(Validable.retrieveAllEmbeddedValidableObjects(getRootObject()));

		// Compute validation steps and notify validation initialization
		long validationStepToNotify = objectsToValidate.stream().filter(validationModel::shouldNotifyValidation)
				.collect(Collectors.counting());
		getValidationModel().getPropertyChangeSupport().firePropertyChange(VALIDATION_START, getRootObject(), validationStepToNotify);

		revalidateNode(rootNode);

		// Notify validation is finished
		getValidationModel().getPropertyChangeSupport().firePropertyChange(VALIDATION_END, null, getRootObject());

		notifyChange();

	}

	private void revalidateNode(ValidationNode<?> node) throws InterruptedException {
		List<ValidationNode<?>> detachedNodes = new ArrayList<>();
		try {
			node.revalidate(detachedNodes);
		}
		finally {
			deleteDetachedNodes(detachedNodes);
		}
	}

	private void deleteDetachedNodes(List<ValidationNode<?>> detachedNodes) {
		for (ValidationNode<?> detachedNode : detachedNodes) {
			if (detachedNode.parentNode == null) {
				detachedNode.delete();
			}
		}
	}

	protected void notifyChange() {
		getPropertyChangeSupport().firePropertyChange("filteredIssues", null, getFilteredIssues());
		getPropertyChangeSupport().firePropertyChange("allErrors", null, getAllErrors());
		getPropertyChangeSupport().firePropertyChange("allWarnings", null, getAllWarnings());
		getPropertyChangeSupport().firePropertyChange("allInfoIssues", null, getAllInfoIssues());
		getPropertyChangeSupport().firePropertyChange("allIssues", null, getAllIssues());

		getPropertyChangeSupport().firePropertyChange("issuesRegarding(V)", false, true);
		getPropertyChangeSupport().firePropertyChange("infoIssuesRegarding(V)", false, true);
		getPropertyChangeSupport().firePropertyChange("errorIssuesRegarding(V)", false, true);
		getPropertyChangeSupport().firePropertyChange("warningIssuesRegarding(V)", false, true);

		getPropertyChangeSupport().firePropertyChange("errorsCount", null, getErrorsCount());
		getPropertyChangeSupport().firePropertyChange("warningsCount", null, getWarningsCount());

	}

	/**
	 * 
	 * @param validable
	 *            the validable of which issues are to be examined
	 * @param validationReport
	 *            a ValidationReport object on which issues are appened or removed
	 * @throws InterruptedException
	 */
	public <V extends Validable> void revalidate(V validable) throws InterruptedException {

		if (validable != null) {
			// System.out.println("Avant : \n" + debug());
			ValidationNode<V> validationNode = getValidationNode(validable);
			if (validationNode != null) {
				revalidateNode(validationNode);
			}
			// System.out.println("Apres : \n" + debug());
		}
		notifyChange();

	}

	public Collection<? extends ValidationIssue<?, ?>> getFilteredIssues() {
		switch (mode) {
			case ALL:
				return getAllIssues();
			case ERRORS:
				return getAllErrors();
			case WARNINGS:
				return getAllWarnings();
			default:
				return getAllIssues();
		}
	}

	public int getErrorsCount() {
		return getAllErrors().size();
	}

	public int getWarningsCount() {
		return getAllWarnings().size();
	}

	public Collection<ValidationIssue<?, ?>> getAllIssues() {
		if (rootNode != null) {
			return (Collection) rootNode.getAllIssues();
		}
		return Collections.emptyList();
	}

	public Collection<ValidationError<?, ?>> getAllErrors() {
		if (rootNode != null) {
			return (Collection) rootNode.getAllErrors();
		}
		return Collections.emptyList();
	}

	public Collection<ValidationWarning<?, ?>> getAllWarnings() {
		if (rootNode != null) {
			return (Collection) rootNode.getAllWarnings();
		}
		return Collections.emptyList();
	}

	public Collection<InformationIssue<?, ?>> getAllInfoIssues() {
		if (rootNode != null) {
			return (Collection) rootNode.getAllInfoIssues();
		}
		return Collections.emptyList();
	}

	public ValidationModel getValidationModel() {
		return validationModel;
	}

	public Validable getRootObject() {
		if (rootNode != null) {
			return rootNode.getObject();
		}
		return null;
	}

	@NotificationUnsafe
	public <V extends Validable> Collection<ValidationIssue<?, ? super V>> issuesRegarding(V object) {

		ValidationNode<V> validationNode = getValidationNode(object);
		if (validationNode != null) {
			return validationNode.getAllIssues();
		}
		return Collections.emptyList();
	}

	@NotificationUnsafe
	public <V extends Validable> Collection<InformationIssue<?, ? super V>> infoIssuesRegarding(V object) {
		ValidationNode<V> validationNode = getValidationNode(object);
		if (validationNode != null) {
			return validationNode.getAllInfoIssues();
		}
		return Collections.emptyList();
	}

	@NotificationUnsafe
	public <V extends Validable> Collection<ValidationError<?, ? super V>> errorIssuesRegarding(V object) {
		ValidationNode<V> validationNode = getValidationNode(object);
		if (validationNode != null) {
			return validationNode.getAllErrors();
		}
		return Collections.emptyList();
	}

	@NotificationUnsafe
	public <V extends Validable> Collection<ValidationWarning<?, ? super V>> warningIssuesRegarding(V object) {
		ValidationNode<V> validationNode = getValidationNode(object);
		if (validationNode != null) {
			return validationNode.getAllWarnings();
		}
		return Collections.emptyList();
	}

	// TODO: perf issues
	public List<ValidationIssue<?, ?>> issuesRegarding(ValidationRule<?, ?> rule) {

		List<ValidationIssue<?, ?>> returned = new ArrayList<>();

		for (ValidationIssue<?, ?> issue : getAllIssues()) {
			if (issue.getCause() == rule) {
				returned.add(issue);
			}
		}

		return returned;
	}

	public String reportAsString() {
		StringBuffer sb = new StringBuffer();
		for (ValidationIssue<?, ?> issue : getAllIssues()) {
			sb.append(issue.toString() + "\n");
		}
		return sb.toString();
	}

	/**
	 * Apply a fix proposal to each of the given issues ("fix all"). Each fix revalidates its object, which replaces the issues of that
	 * object: the issue fixed is the one currently in this report for the same object and rule, not the given one, and an issue whose
	 * problem an earlier fix solved is skipped (PAMELA-D-11)
	 * 
	 * @param issues
	 *            the issues to fix, as they were shown to the user
	 * @param preferredProposalClass
	 *            when an issue has several fix proposals, the class of the one to apply (the first proposal otherwise); may be null
	 * @return the number of fix proposals applied
	 */
	public int applyFixes(Collection<? extends ValidationIssue<?, ?>> issues, Class<?> preferredProposalClass) {
		// What to fix: the object and the rule of each issue, since a revalidation replaces the issue objects
		List<ProblemIssue<?, ?>> toFix = new ArrayList<>();
		for (ValidationIssue<?, ?> issue : new ArrayList<>(issues)) {
			if (issue instanceof ProblemIssue) {
				toFix.add((ProblemIssue<?, ?>) issue);
			}
		}
		int applied = 0;
		for (ProblemIssue<?, ?> issue : toFix) {
			ProblemIssue<?, ?> current = currentIssue(issue);
			if (current == null) {
				continue;
			}
			FixProposal<?, ?> proposal = chooseProposal(current, preferredProposalClass);
			if (proposal != null) {
				proposal.apply(true);
				applied++;
			}
		}
		return applied;
	}

	/**
	 * The issue currently in this report that stands for the given one: itself if it is still there, otherwise an issue of the same
	 * object, rule and message; null when its problem is solved
	 */
	private ProblemIssue<?, ?> currentIssue(ProblemIssue<?, ?> issue) {
		if (issue.getValidationReport() == this) {
			return issue;
		}
		for (ValidationIssue<?, ?> candidate : issuesRegarding(issue.getValidable())) {
			if (candidate instanceof ProblemIssue && ((ProblemIssue<?, ?>) candidate).getValidationRule() == issue.getValidationRule()
					&& Objects.equals(candidate.getMessage(), issue.getMessage())) {
				return (ProblemIssue<?, ?>) candidate;
			}
		}
		return null;
	}

	private static FixProposal<?, ?> chooseProposal(ProblemIssue<?, ?> issue, Class<?> preferredProposalClass) {
		List<? extends FixProposal<?, ?>> proposals = issue.getFixProposals();
		if (proposals.isEmpty()) {
			return null;
		}
		if (preferredProposalClass != null) {
			for (FixProposal<?, ?> proposal : proposals) {
				if (preferredProposalClass.isInstance(proposal)) {
					return proposal;
				}
			}
		}
		return proposals.get(0);
	}

	public void delete() {

		for (ValidationIssue<?, ?> issue : new ArrayList<>(getAllIssues())) {
			issue.delete();
		}

		rootNode.clear();

	}

	public String debug() {
		return debug(getRootNode(), new StringBuffer(), 0).toString();
	}

	public StringBuffer debug(ValidationNode<?> node, StringBuffer sb, int level) {
		sb.append(StringUtils.buildWhiteSpaceIndentation(level * 2) + " * " + node.getObject() + "\n");
		for (ValidationError error : node.getErrors()) {
			sb.append(StringUtils.buildWhiteSpaceIndentation(level * 2 + 2) + " > " + error + "\n");
		}
		for (ValidationWarning warning : node.getWarnings()) {
			sb.append(StringUtils.buildWhiteSpaceIndentation(level * 2 + 2) + " > " + warning + "\n");
		}
		for (InformationIssue info : node.getInfoIssues()) {
			sb.append(StringUtils.buildWhiteSpaceIndentation(level * 2 + 2) + " > " + info + "\n");
		}
		for (ValidationNode<?> childNode : node.getChildNodes()) {
			debug(childNode, sb, level + 1);
		}
		return sb;
	}

}
