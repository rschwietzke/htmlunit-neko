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
import org.w3c.dom.html.HTMLTableCellElement;

/**
 * HTML DOM element implementation for {@code HTMLTableCellElementImpl}.
 */
public class HTMLTableCellElementImpl extends HTMLElementImpl implements HTMLTableCellElement {

    public HTMLTableCellElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public int getCellIndex() {
        int idx = 0;
        final Node parent = getParentNode();
        if (parent != null) {
            for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (n == this) {
                    return idx;
                }
                if (n instanceof HTMLTableCellElementImpl) {
                    idx++;
                }
            }
        }
        return -1;
    }

    @Override
    public String getAbbr() {
        return getAttribute("abbr");
    }

    @Override
    public void setAbbr(final String abbr) {
        setAttribute("abbr", abbr);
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
    public String getAxis() {
        return getAttribute("axis");
    }

    @Override
    public void setAxis(final String axis) {
        setAttribute("axis", axis);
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
    public int getColSpan() {
        return getInteger("colspan");
    }

    @Override
    public void setColSpan(final int colSpan) {
        setAttribute("colspan", String.valueOf(colSpan));
    }

    @Override
    public String getHeaders() {
        return getAttribute("headers");
    }

    @Override
    public void setHeaders(final String headers) {
        setAttribute("headers", headers);
    }

    @Override
    public String getHeight() {
        return getAttribute("height");
    }

    @Override
    public void setHeight(final String height) {
        setAttribute("height", height);
    }

    @Override
    public boolean getNoWrap() {
        return getBinary("nowrap");
    }

    @Override
    public void setNoWrap(final boolean noWrap) {
        setAttribute("nowrap", noWrap);
    }

    @Override
    public int getRowSpan() {
        return getInteger("rowspan");
    }

    @Override
    public void setRowSpan(final int rowSpan) {
        setAttribute("rowspan", String.valueOf(rowSpan));
    }

    @Override
    public String getScope() {
        return getCapitalized("scope");
    }

    @Override
    public void setScope(final String scope) {
        setAttribute("scope", scope);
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
    public String getWidth() {
        return getAttribute("width");
    }

    @Override
    public void setWidth(final String width) {
        setAttribute("width", width);
    }
}
