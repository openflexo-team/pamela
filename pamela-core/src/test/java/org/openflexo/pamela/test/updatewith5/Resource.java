package org.openflexo.pamela.test.updatewith5;

import java.util.List;

import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.annotations.Adder;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.Getter.Cardinality;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.Remover;
import org.openflexo.pamela.annotations.Setter;

/** Resources refer to each other, with cycles */
@ModelEntity
public interface Resource extends AccessibleProxyObject {

	String NAME = "name";
	String NEXT = "next";
	String DEPENDENCIES = "dependencies";

	@Getter(NAME)
	String getName();

	@Setter(NAME)
	void setName(String name);

	@Getter(NEXT)
	Resource getNext();

	@Setter(NEXT)
	void setNext(Resource next);

	@Getter(value = DEPENDENCIES, cardinality = Cardinality.LIST)
	List<Resource> getDependencies();

	@Adder(DEPENDENCIES)
	void addToDependencies(Resource resource);

	@Remover(DEPENDENCIES)
	void removeFromDependencies(Resource resource);
}
