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

import org.htmlunit.cyberneko.xerces.dom.DOMImplementationImpl;
import org.w3c.dom.DOMException;
import org.w3c.dom.html.HTMLDOMImplementation;
import org.w3c.dom.html.HTMLDocument;

/**
 * Singleton {@link HTMLDOMImplementation} factory.
 */
public final class HTMLDOMImplementationImpl extends DOMImplementationImpl implements HTMLDOMImplementation {

    private static final HTMLDOMImplementation INSTANCE = new HTMLDOMImplementationImpl();

    private HTMLDOMImplementationImpl() {
        super();
    }

    @Override
    public HTMLDocument createHTMLDocument(final String title) throws DOMException {
        if (title == null) {
            throw new NullPointerException("HTM014 Argument 'title' is null.");
        }
        final HTMLDocument doc = new HTMLDocumentImpl();
        doc.setTitle(title);
        return doc;
    }

    public static HTMLDOMImplementation getHTMLDOMImplementation() {
        return INSTANCE;
    }
}
