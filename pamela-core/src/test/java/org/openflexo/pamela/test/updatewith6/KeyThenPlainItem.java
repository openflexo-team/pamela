package org.openflexo.pamela.test.updatewith6;

import org.openflexo.pamela.annotations.ModelEntity;

/** Inherits the same property from two entities, which do not agree on what identifies the object */
@ModelEntity
public interface KeyThenPlainItem extends KeyItem, PlainKeyItem {
}
