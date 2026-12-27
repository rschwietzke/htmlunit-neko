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

import org.w3c.dom.html.HTMLLegendElement;

/**
 * HTML DOM element implementation for {@code HTMLLegendElementImpl}.
 */
public class HTMLLegendElementImpl extends HTMLElementImpl implements HTMLLegendElement {

    public HTMLLegendElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public String getAccessKey() {
        return getAttribute("accesskey");
    }

    @Override
    public void setAccessKey(final String accessKey) {
        setAttribute("accesskey", accessKey);
    }

    @Override
    public String getAlign() {
        return getCapitalized("align");
    }

    @Override
    public void setAlign(final String align) {
        setAttribute("align", align);
    }
}
