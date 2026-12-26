package org.openflexo.pamela.test.updatewith6;

import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.Setter;

/** Declares the same property as {@link KeyItem}, without making it an identifier */
@ModelEntity
public interface PlainKeyItem extends Item {

	@Getter(KeyItem.KEY)
	String getKey();

	@Setter(KeyItem.KEY)
	void setKey(String key);
}
