package org.openflexo.pamela.test.updatewith6;

import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.ModelEntity;

/** Declares again the getter of a property, without its weight, and another one with a weight */
@ModelEntity
public interface SpecialItem extends KeyItem {

	@Override
	@Getter(VERSION)
	String getVersion();

	@Override
	@Getter(value = CONTENTS, distanceWeight = 3)
	String getContents();
}
