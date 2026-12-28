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
import org.w3c.dom.html.HTMLTableCaptionElement;
import org.w3c.dom.html.HTMLTableElement;
import org.w3c.dom.html.HTMLTableSectionElement;

/**
 * HTML DOM element implementation for {@code HTMLTableElementImpl}.
 */
public class HTMLTableElementImpl extends HTMLElementImpl implements HTMLTableElement {

    public HTMLTableElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public synchronized HTMLTableCaptionElement getCaption() {
        for (Node n = getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof HTMLTableCaptionElement c) {
                return c;
            }
        }
        return null;
    }

    @Override
    public synchronized void setCaption(final HTMLTableCaptionElement caption) {
        if (caption != null) {
            final HTMLTableCaptionElement existing = getCaption();
            if (existing != null) {
                replaceChild(caption, existing);
            }
            else {
                insertBefore(caption, getFirstChild());
            }
        }
    }

    @Override
    public synchronized HTMLElement createCaption() {
        final HTMLTableCaptionElement existing = getCaption();
        if (existing != null) {
            return existing;
        }
        final HTMLTableCaptionElement cap =
                new HTMLTableCaptionElementImpl((HTMLDocumentImpl) ownerDocument, "CAPTION");
        insertBefore(cap, getFirstChild());
        return cap;
    }

    @Override
    public synchronized void deleteCaption() {
        final HTMLTableCaptionElement existing = getCaption();
        if (existing != null) {
            removeChild(existing);
        }
    }

    @Override
    public synchronized HTMLTableSectionElement getTHead() {
        for (Node n = getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof HTMLTableSectionElement s && "THEAD".equalsIgnoreCase(s.getTagName())) {
                return s;
            }
        }
        return null;
    }

    @Override
    public synchronized void setTHead(final HTMLTableSectionElement tHead) {
        if (tHead != null) {
            final HTMLTableSectionElement existing = getTHead();
            if (existing != null) {
                replaceChild(tHead, existing);
            }
            else {
                appendChild(tHead);
            }
        }
    }

    @Override
    public synchronized HTMLElement createTHead() {
        final HTMLTableSectionElement existing = getTHead();
        if (existing != null) {
            return existing;
        }
        final HTMLTableSectionElement head =
                new HTMLTableSectionElementImpl((HTMLDocumentImpl) ownerDocument, "THEAD");
        appendChild(head);
        return head;
    }

    @Override
    public synchronized void deleteTHead() {
        final HTMLTableSectionElement existing = getTHead();
        if (existing != null) {
            removeChild(existing);
        }
    }

    @Override
    public synchronized HTMLTableSectionElement getTFoot() {
        for (Node n = getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof HTMLTableSectionElement s && "TFOOT".equalsIgnoreCase(s.getTagName())) {
                return s;
            }
        }
        return null;
    }

    @Override
    public synchronized void setTFoot(final HTMLTableSectionElement tFoot) {
        if (tFoot != null) {
            final HTMLTableSectionElement existing = getTFoot();
            if (existing != null) {
                replaceChild(tFoot, existing);
            }
            else {
                appendChild(tFoot);
            }
        }
    }

    @Override
    public synchronized HTMLElement createTFoot() {
        final HTMLTableSectionElement existing = getTFoot();
        if (existing != null) {
            return existing;
        }
        final HTMLTableSectionElement foot =
                new HTMLTableSectionElementImpl((HTMLDocumentImpl) ownerDocument, "TFOOT");
        appendChild(foot);
        return foot;
    }

    @Override
    public synchronized void deleteTFoot() {
        final HTMLTableSectionElement existing = getTFoot();
        if (existing != null) {
            removeChild(existing);
        }
    }

    @Override
    public HTMLCollection getRows() {
        return new HTMLCollectionImpl(this, HTMLCollectionImpl.ROW);
    }

    @Override
    public HTMLCollection getTBodies() {
        return new HTMLCollectionImpl(this, HTMLCollectionImpl.TBODY);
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
    public String getBorder() {
        return getAttribute("border");
    }

    @Override
    public void setBorder(final String border) {
        setAttribute("border", border);
    }

    @Override
    public String getCellPadding() {
        return getAttribute("cellpadding");
    }

    @Override
    public void setCellPadding(final String cellPadding) {
        setAttribute("cellpadding", cellPadding);
    }

    @Override
    public String getCellSpacing() {
        return getAttribute("cellspacing");
    }

    @Override
    public void setCellSpacing(final String cellSpacing) {
        setAttribute("cellspacing", cellSpacing);
    }

    @Override
    public String getFrame() {
        return getCapitalized("frame");
    }

    @Override
    public void setFrame(final String frame) {
        setAttribute("frame", frame);
    }

    @Override
    public String getRules() {
        return getCapitalized("rules");
    }

    @Override
    public void setRules(final String rules) {
        setAttribute("rules", rules);
    }

    @Override
    public String getSummary() {
        return getAttribute("summary");
    }

    @Override
    public void setSummary(final String summary) {
        setAttribute("summary", summary);
    }

    @Override
    public String getWidth() {
        return getAttribute("width");
    }

    @Override
    public void setWidth(final String width) {
        setAttribute("width", width);
    }

    @Override
    public HTMLElement insertRow(final int index) {
        synchronized (this) {
            final HTMLTableRowElementImpl row =
                    new HTMLTableRowElementImpl((HTMLDocumentImpl) ownerDocument, "TR");
            insertRowX(index, row);
            return row;
        }
    }

    void insertRowX(final int index, final HTMLTableRowElementImpl newRow) {
        final HTMLCollection rows = getRows();
        final int len = rows.getLength();
        if (index < -1 || index > len) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR, "Row index out of bounds: " + index);
        }
        if (len == 0) {
            HTMLTableSectionElement lastBody = null;
            for (Node n = getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n instanceof HTMLTableSectionElement sec && "TBODY".equalsIgnoreCase(sec.getTagName())) {
                    lastBody = sec;
                }
            }
            if (lastBody == null) {
                lastBody = new HTMLTableSectionElementImpl((HTMLDocumentImpl) ownerDocument, "TBODY");
                final HTMLTableSectionElement foot = getTFoot();
                insertBefore(lastBody, foot);
            }
            lastBody.appendChild(newRow);
            return;
        }
        if (index == -1 || index == len) {
            final Node lastRow = rows.item(len - 1);
            final Node parent = lastRow.getParentNode();
            parent.insertBefore(newRow, lastRow.getNextSibling());
            return;
        }
        final Node refRow = rows.item(index);
        refRow.getParentNode().insertBefore(newRow, refRow);
    }

    @Override
    public synchronized void deleteRow(final int index) {
        final HTMLCollection rows = getRows();
        final int len = rows.getLength();
        if (index < -1 || index >= len || (index == -1 && len == 0)) {
            throw new DOMException(DOMException.INDEX_SIZE_ERR, "Row index out of bounds: " + index);
        }
        final Node row = rows.item(index == -1 ? len - 1 : index);
        if (row != null && row.getParentNode() != null) {
            row.getParentNode().removeChild(row);
        }
    }

    @Override
    public Node cloneNode(final boolean deep) {
        return super.cloneNode(deep);
    }
}
