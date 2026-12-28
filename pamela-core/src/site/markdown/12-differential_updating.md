---
sidebar_position: 13
---

# Differential updating

Differential updating for object graphs is natively supported using method 
`updateWith(Object)` provided in `AccessibleProxyObject` base API. Calling this method will trigger the computing of the differences between the two referenced object graphs (the receiver of the method and the argument of the method). 

Underlying algorithm perform a match between object beeing addressed for all object properties, trying to associate "similar" objects, and detecting new or absent objects. The reveiver object is then beeing updated according to supplied object, from an incremental manner composed of required method calls for write-access property protocols (`set:`, `addTo:`, `removeFrom:` and `reindex:To:`). 

Similarity between two objects is obtained as the result of the computation of the "distance" between that two objects, using following rules:

- the distance between two objects is always between 0.0 and 1.0
- objects beeing equals with the semantics defined in section \ref{subsub:EqualityComputationSupport} have a related distance equals to 0.0;
- dissimilar objects (objects with different types) have their related distance equals to 1.0;
- distance between two objects with the same type and which are serializable as String (in the context of PAMELA serialization scheme) is given by the levenshtein distance between the two string representations;
 - distance between PAMELA objects is computed while computing distance between property values for all declared *ModelProperty*, with a ponderation specific to related *ModelProperty* (if type of *ModelProperty* refers to a *ModelEntity*, ponderation equals the number of *ModelProperty* of related type, otherwise ponderation values 1). This ponderation may be declared with `@Getter(distanceWeight = ...)`; with 0, the property is ignored by the distance (but still compared by `equalsObject()` and updated);
- a property which has no value (or its default value) in both objects is ignored; a value against none is a difference.

A list of model references is resolved after the owned objects have been matched. For example, when a concept has properties
`x` and `y`, changing its key from `x` to `y` keeps both declarations and redirects the key to the existing `y`.
Targets outside the matching are taken by identity, even when their contents are equal. The new list determines the order.

Use `@Embedded`, `@ComplexEmbedded` or `@CloningStrategy(StrategyType.CLONE)` for owned elements. By default, a list with
a single-valued inverse also owns its elements. An explicit `REFERENCE` strategy overrides that default for a non-embedded list.

The objects of two owned lists are matched as follows:

- the matching retained is the one whose total distance is minimal for the whole list, whatever the properties that differ; the order of the lists only decides between matchings of equal distance;
- two objects whose distance is over 0.5 are not matched: in doubt, an object is a new one;
- an object left alone between the same matched neighbours in both lists, and which differs by only one property, is matched nevertheless;
- an object which is in both lists is matched with itself.

A model may declare the properties that identify an object, with `@Getter(isIdentifier = true)`. Two objects whose identifiers are set and different are always distinct; two objects with the same identifiers are the same one, whatever their contents. When an identifier is not set, the contents decide; when several objects share it, the closest ones are matched. Only a stable key suits: a name that may be edited is no identifier.
