/*
 * Copyright (c) 2017-2026 Ronald Brill
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.htmlunit.cyberneko.xerces.xni;

import org.xml.sax.ext.Attributes2;

/**
 * Attribute list passed to XNI document handlers, extending SAX {@link Attributes2}.
 */
public interface XMLAttributes extends Attributes2 {

    /**
     * Appends an attribute and returns its index.
     *
     * @param attrName attribute qualified name
     * @param attrType attribute type (typically {@code "CDATA"})
     * @param attrValue attribute value
     * @return index of the added attribute
     */
    int addAttribute(QName attrName, String attrType, String attrValue);

    /**
     * Clears all attributes from this list.
     */
    void removeAllAttributes();

    /**
     * Removes the attribute at {@code attrIndex} and shifts subsequent entries left.
     *
     * @param attrIndex 0-based index
     */
    void removeAttributeAt(int attrIndex);

    /**
     * Replaces the name of the attribute at {@code attrIndex}.
     *
     * @param attrIndex 0-based index
     * @param attrName new name
     */
    void setName(int attrIndex, QName attrName);

    /**
     * Copies the name of the attribute at {@code attrIndex} into {@code attrName}.
     *
     * @param attrIndex 0-based index
     * @param attrName target {@link QName}
     */
    void getName(int attrIndex, QName attrName);

    /**
     * Returns the {@link QName} of the attribute at {@code attrIndex}.
     *
     * @param attrIndex 0-based index
     * @return attribute name, or {@code null} if out of range
     */
    QName getName(int attrIndex);

    /**
     * Replaces the value of the attribute at {@code attrIndex}.
     *
     * @param attrIndex 0-based index
     * @param attrValue new value
     */
    void setValue(int attrIndex, String attrValue);

    /**
     * Returns the raw non-normalized attribute value if recorded, or {@code null}.
     *
     * @param attrIndex 0-based index
     * @return non-normalized value or {@code null}
     */
    String getNonNormalizedValue(int attrIndex);

    /**
     * Sets whether the attribute at {@code attrIndex} was explicitly specified in the source.
     *
     * @param attrIndex 0-based index
     * @param specified {@code true} if explicitly present in input
     */
    void setSpecified(int attrIndex, boolean specified);
}
