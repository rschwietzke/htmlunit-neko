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

import org.w3c.dom.Document;
import org.w3c.dom.html.HTMLFrameElement;

/**
 * HTML DOM element implementation for {@code HTMLFrameElementImpl}.
 */
public class HTMLFrameElementImpl extends HTMLElementImpl implements HTMLFrameElement {

    public HTMLFrameElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public String getFrameBorder() {
        return getAttribute("frameborder");
    }

    @Override
    public void setFrameBorder(final String frameBorder) {
        setAttribute("frameborder", frameBorder);
    }

    @Override
    public String getLongDesc() {
        return getAttribute("longdesc");
    }

    @Override
    public void setLongDesc(final String longDesc) {
        setAttribute("longdesc", longDesc);
    }

    @Override
    public String getMarginHeight() {
        return getAttribute("marginheight");
    }

    @Override
    public void setMarginHeight(final String marginHeight) {
        setAttribute("marginheight", marginHeight);
    }

    @Override
    public String getMarginWidth() {
        return getAttribute("marginwidth");
    }

    @Override
    public void setMarginWidth(final String marginWidth) {
        setAttribute("marginwidth", marginWidth);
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
    public boolean getNoResize() {
        return getBinary("noresize");
    }

    @Override
    public void setNoResize(final boolean noResize) {
        setAttribute("noresize", noResize);
    }

    @Override
    public String getScrolling() {
        return getCapitalized("scrolling");
    }

    @Override
    public void setScrolling(final String scrolling) {
        setAttribute("scrolling", scrolling);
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
    public Document getContentDocument() {
        return null;
    }
}
