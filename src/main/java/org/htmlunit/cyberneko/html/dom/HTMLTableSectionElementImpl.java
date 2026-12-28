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
package org.htmlunit.cyberneko.html.dom;

import org.w3c.dom.DOMException;
import org.w3c.dom.Node;
import org.w3c.dom.html.HTMLCollection;
import org.w3c.dom.html.HTMLElement;
import org.w3c.dom.html.HTMLTableSectionElement;

/**
 * HTML DOM element implementation for {@code HTMLTableSectionElementImpl}.
 */
public class HTMLTableSectionElementImpl extends HTMLElementImpl implements HTMLTableSectionElement {

    public HTMLTableSectionElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public String getAlign() {
        return getCapitalized("align");
    }

    @Override
    public void setAlign(final String align) {
        setAttribute("align", align);
    }

    @Override
    public String getCh() {
        return getAttribute("char");
    }

    @Override
    public void setCh(final String ch) {
        setAttribute("char", ch);
    }

    @Override
    public String getChOff() {
        return getAttribute("charoff");
    }

    @Override
    public void setChOff(final String chOff) {
        setAttribute("charoff", chOff);
    }

    @Override
    public String getVAlign() {
        return getAttribute("valign");
    }

    @Override
    public void setVAlign(final String vAlign) {
        setAttribute("valign", vAlign);
    }

    @Override
    public HTMLCollection getRows() {
        return new HTMLCollectionImpl(this, HTMLCollectionImpl.ROW);
    }

    @Override
    public HTMLElement insertRow(final int index) {
        final HTMLTableRowElementImpl row = new HTMLTableRowElementImpl((HTMLDocumentImpl) ownerDocument, "TR");
        insertRowX(index, row);
        return row;
    }

    int insertRowX(final int index, final HTMLTableRowElementImpl newRow) {
        final HTMLCollection rows = getRows();
        final int len = rows.getLength();
        if (index < -1 || index > len) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR, "Row index out of bounds: " + index);
        }
        final Node ref = (index == -1 || index == len) ? null : rows.item(index);
        insertBefore(newRow, ref);
        return index;
    }

    @Override
    public void deleteRow(final int index) {
        deleteRowX(index);
    }

    int deleteRowX(final int index) {
        final HTMLCollection rows = getRows();
        final int len = rows.getLength();
        if (index < -1 || index >= len || (index == -1 && len == 0)) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR, "Row index out of bounds: " + index);
        }
        final int target = index == -1 ? len - 1 : index;
        final Node row = rows.item(target);
        if (row != null) {
            removeChild(row);
            return target;
        }
        return -1;
    }

    @Override
    public Node cloneNode(final boolean deep) {
        return super.cloneNode(deep);
    }
}
