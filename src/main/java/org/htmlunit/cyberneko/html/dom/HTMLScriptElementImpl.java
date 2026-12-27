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

import org.w3c.dom.html.HTMLScriptElement;

/**
 * HTML DOM element implementation for {@code HTMLScriptElementImpl}.
 */
public class HTMLScriptElementImpl extends HTMLElementImpl implements HTMLScriptElement {

    public HTMLScriptElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public String getText() {
        return getTextContent();
    }

    @Override
    public void setText(final String text) {
        setTextContent(text);
    }

    @Override
    public String getHtmlFor() {
        return getAttribute("for");
    }

    @Override
    public void setHtmlFor(final String htmlFor) {
        setAttribute("for", htmlFor);
    }

    @Override
    public String getEvent() {
        return getAttribute("event");
    }

    @Override
    public void setEvent(final String event) {
        setAttribute("event", event);
    }

    @Override
    public String getCharset() {
        return getAttribute("charset");
    }

    @Override
    public void setCharset(final String charset) {
        setAttribute("charset", charset);
    }

    @Override
    public boolean getDefer() {
        return getBinary("defer");
    }

    @Override
    public void setDefer(final boolean defer) {
        setAttribute("defer", defer);
    }

    @Override
    public String getSrc() {
        return getAttribute("src");
    }

    @Override
    public void setSrc(final String src) {
        setAttribute("src", src);
    }

    @Override
    public String getType() {
        return getAttribute("type");
    }

    @Override
    public void setType(final String type) {
        setAttribute("type", type);
    }
}
