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
import org.w3c.dom.html.HTMLFormElement;

/**
 * HTML DOM element implementation for {@code HTMLFormElementImpl}.
 */
public class HTMLFormElementImpl extends HTMLElementImpl implements HTMLFormElement {

    public HTMLFormElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public HTMLCollection getElements() {
        return new HTMLCollectionImpl(this, HTMLCollectionImpl.ELEMENT);
    }

    @Override
    public int getLength() {
        return getElements().getLength();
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
    public String getAcceptCharset() {
        return getAttribute("accept-charset");
    }

    @Override
    public void setAcceptCharset(final String acceptCharset) {
        setAttribute("accept-charset", acceptCharset);
    }

    @Override
    public String getAction() {
        return getAttribute("action");
    }

    @Override
    public void setAction(final String action) {
        setAttribute("action", action);
    }

    @Override
    public String getEnctype() {
        return getCapitalized("enctype");
    }

    @Override
    public void setEnctype(final String enctype) {
        setAttribute("enctype", enctype);
    }

    @Override
    public String getMethod() {
        return getCapitalized("method");
    }

    @Override
    public void setMethod(final String method) {
        setAttribute("method", method);
    }

    @Override
    public String getTarget() {
        return getAttribute("target");
    }

    @Override
    public void setTarget(final String target) {
        setAttribute("target", target);
    }

    @Override
    public void submit() {
        // no-op in standalone DOM
    }

    @Override
    public void reset() {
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
