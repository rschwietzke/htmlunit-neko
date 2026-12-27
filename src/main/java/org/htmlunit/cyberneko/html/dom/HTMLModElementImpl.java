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

import org.w3c.dom.html.HTMLModElement;

/**
 * HTML DOM element implementation for {@code HTMLModElementImpl}.
 */
public class HTMLModElementImpl extends HTMLElementImpl implements HTMLModElement {

    public HTMLModElementImpl(final HTMLDocumentImpl owner, final String name) {
        super(owner, name);
    }

    @Override
    public String getCite() {
        return getAttribute("cite");
    }

    @Override
    public void setCite(final String cite) {
        setAttribute("cite", cite);
    }

    @Override
    public String getDateTime() {
        return getAttribute("datetime");
    }

    @Override
    public void setDateTime(final String dateTime) {
        setAttribute("datetime", dateTime);
    }
}
