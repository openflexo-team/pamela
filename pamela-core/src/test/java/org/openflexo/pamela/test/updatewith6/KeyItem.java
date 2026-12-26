package org.openflexo.pamela.test.updatewith6;

import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.Setter;

/** An item that two properties identify together */
@ModelEntity
public interface KeyItem extends Item {

	String DOMAIN = "domain";
	String KEY = "key";

	@Getter(value = DOMAIN, isIdentifier = true)
	String getDomain();

	@Setter(DOMAIN)
	void setDomain(String domain);

	@Getter(value = KEY, isIdentifier = true)
	String getKey();

	@Setter(KEY)
	void setKey(String key);
}
