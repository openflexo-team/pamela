package org.openflexo.pamela.test.updatewith6;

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
import org.openflexo.pamela.annotations.Setter;

@ModelEntity
public interface Item extends AccessibleProxyObject {

	String NAME = "name";
	String CONTENTS = "contents";
	String VERSION = "version";
	String SIZE = "size";
	String ITEMS = "items";

	@Getter(NAME)
	String getName();

	@Setter(NAME)
	void setName(String name);

	@Getter(CONTENTS)
	String getContents();

	@Setter(CONTENTS)
	void setContents(String contents);

	/** A technical data, never the same in two versions */
	@Getter(value = VERSION, distanceWeight = 0)
	String getVersion();

	@Setter(VERSION)
	void setVersion(String version);

	@Getter(value = SIZE, defaultValue = "0")
	int getSize();

	@Setter(SIZE)
	void setSize(int size);

	@Getter(value = ITEMS, cardinality = Cardinality.LIST)
	@CloningStrategy(StrategyType.CLONE)
	@Embedded
	List<Item> getItems();

	@Adder(ITEMS)
	void addToItems(Item item);

	@Remover(ITEMS)
	void removeFromItems(Item item);

	@Reindexer(ITEMS)
	void moveItemToIndex(Item item, int index);
}
