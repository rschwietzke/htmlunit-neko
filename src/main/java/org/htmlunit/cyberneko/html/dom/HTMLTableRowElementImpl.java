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

import org.w3c.dom.Node;
import org.w3c.dom.html.HTMLCollection;
import org.w3c.dom.html.HTMLElement;
import org.w3c.dom.html.HTMLTableRowElement;

/**
 * HTML DOM element implementation for {@code HTMLTableRowElementImpl}.
 */
public class HTMLTableRowElementImpl extends HTMLElementImpl implements HTMLTableRowElement {

    public HTMLTableRowElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public int getRowIndex() {
        return getRowIndex(getParentNode());
    }

    @Override
    public int getSectionRowIndex() {
        return getRowIndex(getParentNode());
    }

    int getRowIndex(final Node parent) {
        int idx = 0;
        if (parent != null) {
            for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n == this) {
                    return idx;
                }
                if (n instanceof HTMLTableRowElementImpl) {
                    idx++;
                }
            }
        }
        return -1;
    }

    @Override
    public HTMLCollection getCells() {
        return new HTMLCollectionImpl(this, HTMLCollectionImpl.CELL);
    }

    @Override
    public HTMLElement insertCell(final int index) {
        final HTMLTableCellElementImpl cell = new HTMLTableCellElementImpl((HTMLDocumentImpl) ownerDocument, "TD");
        final Node ref = index >= 0 ? getCells().item(index) : null;
        insertBefore(cell, ref);
        return cell;
    }

    @Override
    public void deleteCell(final int index) {
        final Node cell = getCells().item(index);
        if (cell != null) {
            removeChild(cell);
        }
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
    public String getBgColor() {
        return getAttribute("bgcolor");
    }

    @Override
    public void setBgColor(final String bgColor) {
        setAttribute("bgcolor", bgColor);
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
    public Node cloneNode(final boolean deep) {
        return super.cloneNode(deep);
    }
}
