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
import org.w3c.dom.NodeList;
import org.w3c.dom.html.HTMLCollection;
import org.w3c.dom.html.HTMLElement;
import org.w3c.dom.html.HTMLSelectElement;

/**
 * HTML DOM element implementation for {@code HTMLSelectElementImpl}.
 */
public class HTMLSelectElementImpl extends HTMLElementImpl implements HTMLSelectElement, HTMLFormControl {

    public HTMLSelectElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public String getType() {
        return getMultiple() ? "select-multiple" : "select-one";
    }

    @Override
    public String getValue() {
        return getAttribute("value");
    }

    @Override
    public void setValue(final String value) {
        setAttribute("value", value);
    }

    @Override
    public int getSelectedIndex() {
        final HTMLCollection opts = getOptions();
        for (int i = 0; i < opts.getLength(); i++) {
            if (opts.item(i) instanceof HTMLOptionElementImpl opt && opt.getSelected()) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void setSelectedIndex(final int selectedIndex) {
        final HTMLCollection opts = getOptions();
        for (int i = 0; i < opts.getLength(); i++) {
            if (opts.item(i) instanceof HTMLOptionElementImpl opt) {
                opt.setSelected(i == selectedIndex);
            }
        }
    }

    @Override
    public HTMLCollection getOptions() {
        return new HTMLCollectionImpl(this, HTMLCollectionImpl.OPTION);
    }

    @Override
    public int getLength() {
        return getOptions().getLength();
    }

    @Override
    public boolean getDisabled() {
        return getBinary("disabled");
    }

    @Override
    public void setDisabled(final boolean disabled) {
        setAttribute("disabled", disabled);
    }

    @Override
    public boolean getMultiple() {
        return getBinary("multiple");
    }

    @Override
    public void setMultiple(final boolean multiple) {
        setAttribute("multiple", multiple);
    }

    @Override
    public String getName() {
        return getAttribute("name");
    }

    @Override
    public void setName(final String name) {
        setAttribute("name", name);
    }

    @Override
    public int getSize() {
        return getInteger("size");
    }

    @Override
    public void setSize(final int size) {
        setAttribute("size", String.valueOf(size));
    }

    @Override
    public int getTabIndex() {
        return getInteger("tabindex");
    }

    @Override
    public void setTabIndex(final int tabIndex) {
        setAttribute("tabindex", String.valueOf(tabIndex));
    }

    @Override
    public void add(final HTMLElement element, final HTMLElement before) {
        insertBefore(element, before);
    }

    @Override
    public void remove(final int index) {
        final HTMLCollection opts = getOptions();
        final Node node = opts.item(index);
        if (node != null && node.getParentNode() != null) {
            node.getParentNode().removeChild(node);
        }
    }

    @Override
    public void blur() {
        // no-op in standalone DOM
    }

    @Override
    public void focus() {
        // no-op in standalone DOM
    }

    @Override
    public NodeList getChildNodes() {
        return getChildNodesUnoptimized();
    }

    @Override
    public Node cloneNode(final boolean deep) {
        return super.cloneNode(deep);
    }
}
