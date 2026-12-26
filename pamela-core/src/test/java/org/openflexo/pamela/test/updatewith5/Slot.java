package org.openflexo.pamela.test.updatewith5;

import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.Setter;

@ModelEntity
public interface Slot extends AccessibleProxyObject {

	String NAME = "name";
	String RESOURCE = "resource";
	String EXTERNAL = "external";

	@Getter(NAME)
	String getName();

	@Setter(NAME)
	void setName(String name);

	@Getter(RESOURCE)
	Resource getResource();

	@Setter(RESOURCE)
	void setResource(Resource resource);

	/** A plain Java object, that PAMELA does not know */
	@Getter(value = EXTERNAL, ignoreType = true)
	AccessibleProxyObject getExternal();

	@Setter(EXTERNAL)
	void setExternal(AccessibleProxyObject external);
}
