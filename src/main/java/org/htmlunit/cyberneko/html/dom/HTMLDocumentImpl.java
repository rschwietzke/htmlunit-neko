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

import java.util.Locale;

import org.htmlunit.cyberneko.xerces.dom.DocumentImpl;
import org.htmlunit.cyberneko.xerces.dom.ElementImpl;
import org.w3c.dom.Attr;
import org.w3c.dom.DOMException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.w3c.dom.html.HTMLBodyElement;
import org.w3c.dom.html.HTMLCollection;
import org.w3c.dom.html.HTMLDocument;
import org.w3c.dom.html.HTMLElement;
import org.w3c.dom.html.HTMLFrameSetElement;
import org.w3c.dom.html.HTMLHeadElement;
import org.w3c.dom.html.HTMLHtmlElement;
import org.w3c.dom.html.HTMLTitleElement;

/**
 * W3C {@link HTMLDocument} implementation using a zero-reflection JDK 21 {@code switch} expression
 * in {@link #createElement(String)} for fast element construction and full C2 inlining.
 */
public class HTMLDocumentImpl extends DocumentImpl implements HTMLDocument {

    private HTMLCollectionImpl images_;
    private HTMLCollectionImpl applets_;
    private HTMLCollectionImpl links_;
    private HTMLCollectionImpl forms_;
    private HTMLCollectionImpl anchors_;

    public HTMLDocumentImpl() {
        super();
    }

    @Override
    public synchronized Element getDocumentElement() {
        for (Node node = getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof HTMLHtmlElement elem) {
                return elem;
            }
        }
        final Element html = new HTMLHtmlElementImpl(this, "HTML");
        for (Node node = getFirstChild(); node != null;) {
            final Node next = node.getNextSibling();
            if (node.getNodeType() == ELEMENT_NODE) {
                html.appendChild(node);
            }
            node = next;
        }
        appendChild(html);
        return html;
    }

    public synchronized HTMLElement getHead() {
        final Node html = getDocumentElement();
        for (Node node = html.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof HTMLHeadElement head) {
                return head;
            }
        }
        final HTMLElement head = new HTMLHeadElementImpl(this, "HEAD");
        html.insertBefore(head, html.getFirstChild());
        return head;
    }

    @Override
    public synchronized String getTitle() {
        final HTMLElement head = getHead();
        final NodeList list = head.getElementsByTagName("TITLE");
        if (list.getLength() > 0) {
            return ((HTMLTitleElement) list.item(0)).getText();
        }
        return "";
    }

    @Override
    public synchronized void setTitle(final String newTitle) {
        final HTMLElement head = getHead();
        final NodeList list = head.getElementsByTagName("TITLE");
        if (list.getLength() > 0) {
            ((HTMLTitleElement) list.item(0)).setText(newTitle);
        }
        else {
            final HTMLTitleElement title = new HTMLTitleElementImpl(this, "TITLE");
            title.setText(newTitle);
            head.appendChild(title);
        }
    }

    @Override
    public synchronized HTMLElement getBody() {
        final Node html = getDocumentElement();
        final Node head = getHead();
        for (Node node = head.getNextSibling(); node != null; node = node.getNextSibling()) {
            if (node instanceof HTMLBodyElement || node instanceof HTMLFrameSetElement) {
                return (HTMLElement) node;
            }
        }
        final HTMLElement body = new HTMLBodyElementImpl(this, "BODY");
        html.appendChild(body);
        return body;
    }

    @Override
    public synchronized void setBody(final HTMLElement newBody) {
        final Node html = getDocumentElement();
        final Node head = getHead();
        for (Node node = head.getNextSibling(); node != null; node = node.getNextSibling()) {
            if (node instanceof HTMLBodyElement || node instanceof HTMLFrameSetElement) {
                if (node == newBody) {
                    return;
                }
                html.replaceChild(newBody, node);
                return;
            }
        }
        html.appendChild(newBody);
    }

    @Override
    public synchronized Element getElementById(final String elementId) {
        final Element fast = super.getElementById(elementId);
        if (fast != null) {
            return fast;
        }
        return findElementById(elementId, this);
    }

    private static Element findElementById(final String id, final Node node) {
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element elem) {
                if (id.equals(elem.getAttribute("id"))) {
                    return elem;
                }
                final Element nested = findElementById(id, elem);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    @Override
    public NodeList getElementsByName(final String elementName) {
        return new NameNodeListImpl(this, elementName);
    }

    @Override
    public final NodeList getElementsByTagName(final String tagName) {
        return new HTMLElementImpl.CaseInsensitiveTagNameList(this, tagName);
    }

    @Override
    public final NodeList getElementsByTagNameNS(final String namespaceURI, final String localName) {
        if (namespaceURI != null && !namespaceURI.isEmpty()) {
            return super.getElementsByTagNameNS(namespaceURI, localName);
        }
        return getElementsByTagName(localName);
    }

    @Override
    public Element createElementNS(final String namespaceURI, final String qualifiedName, final String localpart)
            throws DOMException {
        if (namespaceURI == null || namespaceURI.isEmpty()) {
            return createElement(qualifiedName);
        }
        if (org.htmlunit.cyberneko.filters.NamespaceBinder.XHTML_1_0_URI.equals(namespaceURI)
                && localpart != null
                && ("body".equalsIgnoreCase(localpart)
                        || "html".equalsIgnoreCase(localpart)
                        || "head".equalsIgnoreCase(localpart)
                        || "frameset".equalsIgnoreCase(localpart))) {
            return createElement(localpart);
        }
        return super.createElementNS(namespaceURI, qualifiedName, localpart);
    }

    @Override
    public Element createElementNS(final String namespaceURI, final String qualifiedName) {
        if (namespaceURI == null || namespaceURI.isEmpty()) {
            return createElement(qualifiedName);
        }
        return super.createElementNS(namespaceURI, qualifiedName);
    }

    @Override
    public Element createElement(final String tagName) throws DOMException {
        // Direct JDK 21 switch dispatch eliminates reflection & varargs allocation.
        return switch (toUpperAscii(tagName)) {
            case "A" -> new HTMLAnchorElementImpl(this, tagName);
            case "APPLET" -> new HTMLAppletElementImpl(this, tagName);
            case "AREA" -> new HTMLAreaElementImpl(this, tagName);
            case "BASE" -> new HTMLBaseElementImpl(this, tagName);
            case "BASEFONT" -> new HTMLBaseFontElementImpl(this, tagName);
            case "BLOCKQUOTE", "Q" -> new HTMLQuoteElementImpl(this, tagName);
            case "BODY" -> new HTMLBodyElementImpl(this, tagName);
            case "BR" -> new HTMLBRElementImpl(this, tagName);
            case "BUTTON" -> new HTMLButtonElementImpl(this, tagName);
            case "CAPTION" -> new HTMLTableCaptionElementImpl(this, tagName);
            case "COL", "COLGROUP" -> new HTMLTableColElementImpl(this, tagName);
            case "DEL", "INS" -> new HTMLModElementImpl(this, tagName);
            case "DIR" -> new HTMLDirectoryElementImpl(this, tagName);
            case "DIV" -> new HTMLDivElementImpl(this, tagName);
            case "DL" -> new HTMLDListElementImpl(this, tagName);
            case "FIELDSET" -> new HTMLFieldSetElementImpl(this, tagName);
            case "FONT" -> new HTMLFontElementImpl(this, tagName);
            case "FORM" -> new HTMLFormElementImpl(this, tagName);
            case "FRAME" -> new HTMLFrameElementImpl(this, tagName);
            case "FRAMESET" -> new HTMLFrameSetElementImpl(this, tagName);
            case "H1", "H2", "H3", "H4", "H5", "H6" -> new HTMLHeadingElementImpl(this, tagName);
            case "HEAD" -> new HTMLHeadElementImpl(this, tagName);
            case "HR" -> new HTMLHRElementImpl(this, tagName);
            case "HTML" -> new HTMLHtmlElementImpl(this, tagName);
            case "IFRAME" -> new HTMLIFrameElementImpl(this, tagName);
            case "IMG" -> new HTMLImageElementImpl(this, tagName);
            case "INPUT" -> new HTMLInputElementImpl(this, tagName);
            case "ISINDEX" -> new HTMLIsIndexElementImpl(this, tagName);
            case "LABEL" -> new HTMLLabelElementImpl(this, tagName);
            case "LEGEND" -> new HTMLLegendElementImpl(this, tagName);
            case "LI" -> new HTMLLIElementImpl(this, tagName);
            case "LINK" -> new HTMLLinkElementImpl(this, tagName);
            case "MAP" -> new HTMLMapElementImpl(this, tagName);
            case "MENU" -> new HTMLMenuElementImpl(this, tagName);
            case "META" -> new HTMLMetaElementImpl(this, tagName);
            case "OBJECT" -> new HTMLObjectElementImpl(this, tagName);
            case "OL" -> new HTMLOListElementImpl(this, tagName);
            case "OPTGROUP" -> new HTMLOptGroupElementImpl(this, tagName);
            case "OPTION" -> new HTMLOptionElementImpl(this, tagName);
            case "P" -> new HTMLParagraphElementImpl(this, tagName);
            case "PARAM" -> new HTMLParamElementImpl(this, tagName);
            case "PRE" -> new HTMLPreElementImpl(this, tagName);
            case "SCRIPT" -> new HTMLScriptElementImpl(this, tagName);
            case "SELECT" -> new HTMLSelectElementImpl(this, tagName);
            case "STYLE" -> new HTMLStyleElementImpl(this, tagName);
            case "TABLE" -> new HTMLTableElementImpl(this, tagName);
            case "TBODY", "TFOOT", "THEAD" -> new HTMLTableSectionElementImpl(this, tagName);
            case "TD", "TH" -> new HTMLTableCellElementImpl(this, tagName);
            case "TEXTAREA" -> new HTMLTextAreaElementImpl(this, tagName);
            case "TITLE" -> new HTMLTitleElementImpl(this, tagName);
            case "TR" -> new HTMLTableRowElementImpl(this, tagName);
            case "UL" -> new HTMLUListElementImpl(this, tagName);
            default -> new HTMLElementImpl(this, tagName);
        };
    }

    @Override
    public Attr createAttribute(final String name) throws DOMException {
        return super.createAttribute(name);
    }

    @Override
    public String getReferrer() {
        return null;
    }

    @Override
    public String getDomain() {
        return null;
    }

    @Override
    public String getURL() {
        return getDocumentURI();
    }

    @Override
    public String getCookie() {
        return null;
    }

    @Override
    public void setCookie(final String cookie) {
        // unsupported in standalone DOM
    }

    @Override
    public HTMLCollection getImages() {
        if (images_ == null) {
            images_ = new HTMLCollectionImpl(getBody(), HTMLCollectionImpl.IMAGE);
        }
        return images_;
    }

    @Override
    public HTMLCollection getApplets() {
        if (applets_ == null) {
            applets_ = new HTMLCollectionImpl(getBody(), HTMLCollectionImpl.APPLET);
        }
        return applets_;
    }

    @Override
    public HTMLCollection getLinks() {
        if (links_ == null) {
            links_ = new HTMLCollectionImpl(getBody(), HTMLCollectionImpl.LINK);
        }
        return links_;
    }

    @Override
    public HTMLCollection getForms() {
        if (forms_ == null) {
            forms_ = new HTMLCollectionImpl(getBody(), HTMLCollectionImpl.FORM);
        }
        return forms_;
    }

    @Override
    public HTMLCollection getAnchors() {
        if (anchors_ == null) {
            anchors_ = new HTMLCollectionImpl(getBody(), HTMLCollectionImpl.ANCHOR);
        }
        return anchors_;
    }

    @Override
    public void open() {
        // unsupported in standalone DOM
    }

    @Override
    public void close() {
        // unsupported in standalone DOM
    }

    @Override
    public void write(final String text) {
        if (text != null) {
            final Text node = createTextNode(text);
            getBody().appendChild(node);
        }
    }

    @Override
    public void writeln(final String text) {
        write(text + "\n");
    }

    @Override
    public Node cloneNode(final boolean deep) {
        final HTMLDocumentImpl copy = new HTMLDocumentImpl();
        cloneNode(copy, deep);
        return copy;
    }

    @Override
    protected boolean canRenameElements(final String newNamespaceURI, final String newName, final ElementImpl el) {
        if (newNamespaceURI != null) {
            return false;
        }
        return el.getClass() == elementClassFor(toUpperAscii(newName));
    }

    private static Class<? extends HTMLElementImpl> elementClassFor(final String upperName) {
        return switch (upperName) {
            case "A" -> HTMLAnchorElementImpl.class;
            case "APPLET" -> HTMLAppletElementImpl.class;
            case "AREA" -> HTMLAreaElementImpl.class;
            case "BASE" -> HTMLBaseElementImpl.class;
            case "BASEFONT" -> HTMLBaseFontElementImpl.class;
            case "BLOCKQUOTE", "Q" -> HTMLQuoteElementImpl.class;
            case "BODY" -> HTMLBodyElementImpl.class;
            case "BR" -> HTMLBRElementImpl.class;
            case "BUTTON" -> HTMLButtonElementImpl.class;
            case "CAPTION" -> HTMLTableCaptionElementImpl.class;
            case "COL", "COLGROUP" -> HTMLTableColElementImpl.class;
            case "DEL", "INS" -> HTMLModElementImpl.class;
            case "DIR" -> HTMLDirectoryElementImpl.class;
            case "DIV" -> HTMLDivElementImpl.class;
            case "DL" -> HTMLDListElementImpl.class;
            case "FIELDSET" -> HTMLFieldSetElementImpl.class;
            case "FONT" -> HTMLFontElementImpl.class;
            case "FORM" -> HTMLFormElementImpl.class;
            case "FRAME" -> HTMLFrameElementImpl.class;
            case "FRAMESET" -> HTMLFrameSetElementImpl.class;
            case "H1", "H2", "H3", "H4", "H5", "H6" -> HTMLHeadingElementImpl.class;
            case "HEAD" -> HTMLHeadElementImpl.class;
            case "HR" -> HTMLHRElementImpl.class;
            case "HTML" -> HTMLHtmlElementImpl.class;
            case "IFRAME" -> HTMLIFrameElementImpl.class;
            case "IMG" -> HTMLImageElementImpl.class;
            case "INPUT" -> HTMLInputElementImpl.class;
            case "ISINDEX" -> HTMLIsIndexElementImpl.class;
            case "LABEL" -> HTMLLabelElementImpl.class;
            case "LEGEND" -> HTMLLegendElementImpl.class;
            case "LI" -> HTMLLIElementImpl.class;
            case "LINK" -> HTMLLinkElementImpl.class;
            case "MAP" -> HTMLMapElementImpl.class;
            case "MENU" -> HTMLMenuElementImpl.class;
            case "META" -> HTMLMetaElementImpl.class;
            case "OBJECT" -> HTMLObjectElementImpl.class;
            case "OL" -> HTMLOListElementImpl.class;
            case "OPTGROUP" -> HTMLOptGroupElementImpl.class;
            case "OPTION" -> HTMLOptionElementImpl.class;
            case "P" -> HTMLParagraphElementImpl.class;
            case "PARAM" -> HTMLParamElementImpl.class;
            case "PRE" -> HTMLPreElementImpl.class;
            case "SCRIPT" -> HTMLScriptElementImpl.class;
            case "SELECT" -> HTMLSelectElementImpl.class;
            case "STYLE" -> HTMLStyleElementImpl.class;
            case "TABLE" -> HTMLTableElementImpl.class;
            case "TBODY", "TFOOT", "THEAD" -> HTMLTableSectionElementImpl.class;
            case "TD", "TH" -> HTMLTableCellElementImpl.class;
            case "TEXTAREA" -> HTMLTextAreaElementImpl.class;
            case "TITLE" -> HTMLTitleElementImpl.class;
            case "TR" -> HTMLTableRowElementImpl.class;
            case "UL" -> HTMLUListElementImpl.class;
            default -> HTMLElementImpl.class;
        };
    }

    private static String toUpperAscii(final String s) {
        final int len = s.length();
        for (int i = 0; i < len; i++) {
            final char c = s.charAt(i);
            if (c >= 'a' && c <= 'z') {
                final char[] buf = s.toCharArray();
                buf[i] = (char) (c - 32);
                for (int j = i + 1; j < len; j++) {
                    final char cj = buf[j];
                    if (cj >= 'a' && cj <= 'z') {
                        buf[j] = (char) (cj - 32);
                    }
                }
                return new String(buf);
            }
        }
        return s;
    }
}
