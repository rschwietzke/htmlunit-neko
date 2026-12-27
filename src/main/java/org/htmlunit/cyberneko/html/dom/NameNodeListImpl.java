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

import org.htmlunit.cyberneko.xerces.dom.DeepNodeListImpl;
import org.htmlunit.cyberneko.xerces.dom.ElementImpl;
import org.htmlunit.cyberneko.xerces.dom.NodeImpl;
import org.w3c.dom.Node;

/**
 * Live node list matching elements by their {@code name} attribute (used by {@code getElementsByName}).
 */
public class NameNodeListImpl extends DeepNodeListImpl {

    public NameNodeListImpl(final NodeImpl rootNode, final String tagName) {
        super(rootNode, tagName);
    }

    @Override
    protected Node nextMatchingElementAfter(Node current) {
        while (current != null) {
            if (current.hasChildNodes()) {
                current = current.getFirstChild();
            }
            else if (current != rootNode_ && current.getNextSibling() != null) {
                current = current.getNextSibling();
            }
            else {
                Node next = null;
                while (current != rootNode_) {
                    next = current.getNextSibling();
                    if (next != null) {
                        break;
                    }
                    current = current.getParentNode();
                }
                current = next;
            }
            if (current != rootNode_ && current instanceof ElementImpl elem) {
                final String name = elem.getAttribute("name");
                if ("*".equals(tagName_) || tagName_.equals(name)) {
                    return elem;
                }
            }
        }
        return null;
    }
}
