package org.openflexo.pamela.test.updatewith5;

import java.util.List;

import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.annotations.Adder;
import org.openflexo.pamela.annotations.CloningStrategy;
import org.openflexo.pamela.annotations.CloningStrategy.StrategyType;
import org.openflexo.pamela.annotations.Embedded;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.Getter.Cardinality;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.Reindexer;
import org.openflexo.pamela.annotations.Remover;

/** What is merged: it holds slots, which refer to resources that do not belong to it */
@ModelEntity
public interface Document extends AccessibleProxyObject {

	String SLOTS = "slots";
	String EXTERNALS = "externals";

	@Getter(value = SLOTS, cardinality = Cardinality.LIST)
	@CloningStrategy(StrategyType.CLONE)
	@Embedded
	List<Slot> getSlots();

	@Adder(SLOTS)
	void addToSlots(Slot slot);

	@Remover(SLOTS)
	void removeFromSlots(Slot slot);

	@Reindexer(SLOTS)
	void moveSlotToIndex(Slot slot, int index);

	/** Plain Java objects, that PAMELA does not know */
	@Getter(value = EXTERNALS, cardinality = Cardinality.LIST, ignoreType = true)
	List<AccessibleProxyObject> getExternals();

	@Adder(EXTERNALS)
	void addToExternals(AccessibleProxyObject external);

	@Remover(EXTERNALS)
	void removeFromExternals(AccessibleProxyObject external);

	@Reindexer(EXTERNALS)
	void moveExternalToIndex(AccessibleProxyObject external, int index);
}
