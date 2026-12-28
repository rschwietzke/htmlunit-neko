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
import org.w3c.dom.html.HTMLOptionElement;
import org.w3c.dom.html.HTMLSelectElement;

/**
 * HTML DOM element implementation for {@code HTMLOptionElementImpl}.
 */
public class HTMLOptionElementImpl extends HTMLElementImpl implements HTMLOptionElement {

    public HTMLOptionElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public boolean getDefaultSelected() {
        return getBinary("selected");
    }

    @Override
    public void setDefaultSelected(final boolean defaultSelected) {
        setAttribute("selected", defaultSelected);
    }

    @Override
    public String getText() {
        return getTextContent();
    }

    @Override
    public int getIndex() {
        Node parent = getParentNode();
        while (parent != null && !(parent instanceof HTMLSelectElement)) {
            parent = parent.getParentNode();
        }
        if (parent != null) {
            final NodeList options = ((HTMLSelectElement) parent).getElementsByTagName("OPTION");
            final int len = options.getLength();
            for (int i = 0; i < len; i++) {
                if (options.item(i) == this) {
                    return i;
                }
            }
        }
        return -1;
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
    public String getLabel() {
        return getAttribute("label");
    }

    @Override
    public void setLabel(final String label) {
        setAttribute("label", label);
    }

    @Override
    public boolean getSelected() {
        return getBinary("selected");
    }

    @Override
    public void setSelected(final boolean selected) {
        setAttribute("selected", selected);
    }

    @Override
    public String getValue() {
        return getAttribute("value");
    }

    @Override
    public void setValue(final String value) {
        setAttribute("value", value);
    }
}
