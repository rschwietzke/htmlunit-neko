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
import org.w3c.dom.html.HTMLMapElement;

/**
 * HTML DOM element implementation for {@code HTMLMapElementImpl}.
 */
public class HTMLMapElementImpl extends HTMLElementImpl implements HTMLMapElement {

    public HTMLMapElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public HTMLCollection getAreas() {
        return new HTMLCollectionImpl(this, HTMLCollectionImpl.AREA);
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
    public Node cloneNode(final boolean deep) {
        return super.cloneNode(deep);
    }
}
