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
package org.htmlunit.cyberneko;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import org.htmlunit.cyberneko.html.dom.HTMLDocumentImpl;
import org.htmlunit.cyberneko.parsers.DOMParser;
import org.htmlunit.cyberneko.util.FastHashMap;
import org.htmlunit.cyberneko.util.FastNameSet;
import org.htmlunit.cyberneko.util.SimpleArrayList;
import org.htmlunit.cyberneko.util.SystemIdResolver;
import org.htmlunit.cyberneko.xerces.dom.DOMImplementationImpl;
import org.htmlunit.cyberneko.xerces.dom.DocumentImpl;
import org.htmlunit.cyberneko.xerces.dom.NodeImpl;
import org.htmlunit.cyberneko.xerces.xni.parser.XMLInputSource;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.Text;
import org.w3c.dom.html.HTMLElement;
import org.w3c.dom.html.HTMLOptionElement;
import org.w3c.dom.html.HTMLSelectElement;
import org.w3c.dom.html.HTMLTableElement;
import org.w3c.dom.html.HTMLTableRowElement;
import org.w3c.dom.html.HTMLTextAreaElement;

/**
 * Regression tests for W3C DOM Core, HTML DOM Level 2, {@link DOMParser}, and utility collections.
 *
 * @author Ronald Brill
 */
public class DomAndUtilsRegressionTest {

    @Test
    public void parentNodeInsertBeforeSelfPreservesSiblingStructure() {
        final DocumentImpl doc = new DocumentImpl();
        final Element parent = doc.createElement("parent");
        final Element a = doc.createElement("a");
        final Element b = doc.createElement("b");
        final Element c = doc.createElement("c");
        parent.appendChild(a);
        parent.appendChild(b);
        parent.appendChild(c);

        assertSame(a, parent.insertBefore(a, a));
        assertSame(b, parent.insertBefore(b, b));
        assertSame(c, parent.insertBefore(c, c));

        assertEquals(3, parent.getChildNodes().getLength());
        assertSame(a, parent.getFirstChild());
        assertSame(b, a.getNextSibling());
        assertSame(c, b.getNextSibling());
        assertNull(c.getNextSibling());
        assertSame(c, parent.getLastChild());
    }

    @Test
    public void attrChildManipulationValidatesDocumentHierarchyDetachesAndSyncsId() {
        final DocumentImpl doc1 = new DocumentImpl();
        final DocumentImpl doc2 = new DocumentImpl();
        final Element el = doc1.createElement("div");
        doc1.appendChild(el);

        final Attr attr1 = doc1.createAttribute("id");
        attr1.setValue("init");
        el.setAttributeNode(attr1);
        el.setIdAttributeNode(attr1, true);
        assertSame(el, doc1.getElementById("init"));

        // Self-insertion and wrong-document child insertion must fail cleanly.
        assertThrows(DOMException.class, () -> attr1.appendChild(attr1));
        final Text foreignText = doc2.createTextNode("foreign");
        assertThrows(DOMException.class, () -> attr1.appendChild(foreignText));

        // Moving a child Text node from attr2 into attr1 detaches from attr2 and updates getElementById.
        final Attr attr2 = doc1.createAttribute("title");
        final Text moved = doc1.createTextNode("-moved");
        attr2.appendChild(moved);
        assertEquals("-moved", attr2.getValue());

        attr1.appendChild(moved);
        assertEquals("", attr2.getValue());
        assertSame(attr1, moved.getParentNode());
        assertEquals("init-moved", attr1.getValue());
        assertNull(doc1.getElementById("init"));
        assertSame(el, doc1.getElementById("init-moved"));
    }

    @Test
    public void attributeMapPreservesBinarySearchOrderAcrossSetNamedItemNsSetPrefixAndRenameNode() {
        final DocumentImpl doc = new DocumentImpl();
        final Element el = doc.createElementNS("urn:root", "root");
        doc.appendChild(el);

        // Insert out of alphabetical order via namespace-aware APIs.
        el.setAttributeNS("urn:z", "z:attr", "vz");
        el.setAttributeNS("urn:a", "a:attr", "va");
        el.setAttributeNS("urn:m", "m:attr", "vm");

        assertEquals("va", el.getAttribute("a:attr"));
        assertEquals("vm", el.getAttribute("m:attr"));
        assertEquals("vz", el.getAttribute("z:attr"));
        assertEquals("", el.getAttributeNS("", "nonexistent"));

        // Mutating prefix re-sorts the attribute inside AttributeMap.
        final Attr zAttr = el.getAttributeNodeNS("urn:z", "attr");
        assertNotNull(zAttr);
        zAttr.setPrefix("b");
        assertEquals("vz", el.getAttribute("b:attr"));
        assertEquals("va", el.getAttribute("a:attr"));
        assertEquals("vm", el.getAttribute("m:attr"));

        // Renaming attribute via Document.renameNode also preserves binary-search lookup.
        doc.renameNode(zAttr, "urn:z", "y:attr");
        assertEquals("vz", el.getAttribute("y:attr"));
        assertEquals("va", el.getAttribute("a:attr"));
        assertEquals("vm", el.getAttribute("m:attr"));
    }

    @Test
    public void domParserBalanceTagsFalseFlushesUnclosedElementTextSurvivesStrayEndAndMergesCdata()
            throws Exception {
        final DOMParser unbalanced = new DOMParser(DocumentImpl.class);
        unbalanced.setFeature("http://cyberneko.org/html/features/balance-tags", false);
        unbalanced.parse(new XMLInputSource(null, null, null,
                new StringReader("</div><div>hello &amp; world"), null));
        final Document doc = unbalanced.getDocument();
        final Element div = doc.getDocumentElement();
        assertNotNull(div);
        assertEquals("div", div.getTagName());
        assertEquals("hello & world", div.getTextContent());

        // create-cdata-nodes=false merges CDATA content seamlessly into adjacent Text node.
        final DOMParser mergedCdata = new DOMParser(DocumentImpl.class);
        mergedCdata.setFeature("http://cyberneko.org/html/features/scanner/cdata-sections", true);
        mergedCdata.setFeature("http://apache.org/xml/features/create-cdata-nodes", false);
        mergedCdata.parse(new XMLInputSource(null, null, null,
                new StringReader("<html><body><div>a<![CDATA[b]]>c</div></body></html>"), null));
        final Element cdataDiv = (Element) mergedCdata.getDocument().getElementsByTagName("div").item(0);
        assertEquals(1, cdataDiv.getChildNodes().getLength());
        assertEquals(Node.TEXT_NODE, cdataDiv.getFirstChild().getNodeType());
        assertEquals("abc", cdataDiv.getTextContent());
    }

    @Test
    public void htmlDocumentEmptyIdAndCaseInsensitiveAttributes() {
        final HTMLDocumentImpl doc = new HTMLDocumentImpl();
        final HTMLElement div = (HTMLElement) doc.createElement("div");
        doc.getBody().appendChild(div);

        assertNull(doc.getElementById(""));
        assertNull(doc.getElementById(null));
        assertEquals("", div.getAttribute(null));
        assertNull(div.getAttributeNode(null));

        div.setAttribute("DATA-KEY", "v1");
        assertTrue(div.hasAttribute("data-key"));
        assertTrue(div.hasAttribute("DATA-KEY"));
        assertEquals("v1", div.getAttribute("data-key"));
        assertEquals("v1", div.getAttribute("DATA-KEY"));

        div.setAttribute("data-key", "v2");
        assertEquals(1, div.getAttributes().getLength());
        assertEquals("v2", div.getAttribute("DATA-KEY"));

        div.removeAttribute("data-key");
        assertFalse(div.hasAttribute("DATA-KEY"));
    }

    @Test
    public void nodeNormalizeAndCompareDocumentPositionOnAttrsAndCrossDocument() {
        final DocumentImpl doc1 = new DocumentImpl();
        final Element root = doc1.createElement("root");
        doc1.appendChild(root);

        root.appendChild(doc1.createTextNode(""));
        root.appendChild(doc1.createTextNode("hel"));
        root.appendChild(doc1.createTextNode("lo"));
        root.appendChild(doc1.createCDATASection("raw"));
        root.appendChild(doc1.createTextNode(""));

        final Attr attr = doc1.createAttribute("k");
        attr.appendChild(doc1.createTextNode("a"));
        attr.appendChild(doc1.createTextNode("b"));
        root.setAttributeNode(attr);

        root.normalize();
        assertEquals(2, root.getChildNodes().getLength());
        assertEquals("hello", root.getFirstChild().getNodeValue());
        assertEquals(Node.CDATA_SECTION_NODE, root.getLastChild().getNodeType());
        assertEquals(1, attr.getChildNodes().getLength());
        assertEquals("ab", attr.getValue());

        // Attribute vs owner element vs child ordering
        final Node firstChild = root.getFirstChild();
        assertEquals(NodeImpl.DOCUMENT_POSITION_IS_CONTAINED | NodeImpl.DOCUMENT_POSITION_FOLLOWING,
                root.compareDocumentPosition(attr));
        assertEquals(NodeImpl.DOCUMENT_POSITION_FOLLOWING, attr.compareDocumentPosition(firstChild));
        assertEquals(NodeImpl.DOCUMENT_POSITION_PRECEDING, firstChild.compareDocumentPosition(attr));

        // Cross-document comparison must be antisymmetric
        final DocumentImpl doc2 = new DocumentImpl();
        final Element otherRoot = doc2.createElement("other");
        doc2.appendChild(otherRoot);
        final short pos12 = root.compareDocumentPosition(otherRoot);
        final short pos21 = otherRoot.compareDocumentPosition(root);
        assertTrue((pos12 & NodeImpl.DOCUMENT_POSITION_DISCONNECTED) != 0);
        assertTrue(((pos12 & NodeImpl.DOCUMENT_POSITION_FOLLOWING) != 0)
                ^ ((pos21 & NodeImpl.DOCUMENT_POSITION_FOLLOWING) != 0));
    }

    @Test
    public void domLevel3NamespaceChecksAdoptNodeAndImportNode() {
        final DOMImplementation impl = DOMImplementationImpl.getDOMImplementation();
        assertThrows(DOMException.class, () -> impl.createDocument("urn:test", null, null));

        final DocumentImpl doc1 = new DocumentImpl();
        assertThrows(DOMException.class, () -> doc1.createElementNS(null, "p:local"));
        assertThrows(DOMException.class, () -> doc1.createElementNS("urn:test", "xmlns:foo"));
        assertThrows(DOMException.class, () -> doc1.createAttributeNS("urn:test", "xmlns"));
        assertThrows(DOMException.class, () -> doc1.createAttributeNS("urn:test", "xml:lang"));

        final DocumentType dt = impl.createDocumentType("html", null, null);
        final Document docWithDt = impl.createDocument("http://www.w3.org/1999/xhtml", "html", dt);
        assertThrows(DOMException.class, () -> doc1.importNode(dt, false));
        assertThrows(DOMException.class, () -> doc1.adoptNode(docWithDt));
        assertThrows(DOMException.class, () -> doc1.adoptNode(dt));

        final Element owner = docWithDt.getDocumentElement();
        owner.setAttribute("class", "btn");
        final Attr classAttr = owner.getAttributeNode("class");
        final Node adopted = doc1.adoptNode(classAttr);
        assertSame(classAttr, adopted);
        assertNull(classAttr.getOwnerElement());
        assertSame(doc1, classAttr.getOwnerDocument());
        assertFalse(owner.hasAttribute("class"));
    }

    @Test
    public void htmlDomTextAreaOptionTableAndCdataSplitText() throws Exception {
        final DOMParser parser = new DOMParser(HTMLDocumentImpl.class);
        parser.parse(new XMLInputSource(null, null, null, new StringReader(
                "<html><body>"
                + "<textarea id='ta'>initial</textarea>"
                + "<select id='sel'><option id='o0'>A</option><option id='o1'>B</option></select>"
                + "<table id='outer'><thead><tr id='r0'><td>h</td></tr></thead>"
                + "<tfoot><tr id='r2'><td>f</td></tr></tfoot>"
                + "<tbody><tr id='r1'><td><table id='inner'><tr id='nestedRow'><td>n</td></tr></table></td></tr>"
                + "</tbody></table>"
                + "</body></html>"), null));
        final HTMLDocumentImpl doc = (HTMLDocumentImpl) parser.getDocument();

        final HTMLTextAreaElement ta = (HTMLTextAreaElement) doc.getElementById("ta");
        assertEquals("textarea", ta.getType());
        assertEquals("initial", ta.getValue());
        assertEquals("initial", ta.getDefaultValue());
        ta.setValue("updated");
        assertEquals("updated", ta.getValue());

        final HTMLSelectElement sel = (HTMLSelectElement) doc.getElementById("sel");
        assertNotNull(sel);
        assertEquals(0, ((HTMLOptionElement) doc.getElementById("o0")).getIndex());
        assertEquals(1, ((HTMLOptionElement) doc.getElementById("o1")).getIndex());

        final HTMLTableElement outer = (HTMLTableElement) doc.getElementById("outer");
        assertEquals(0, ((HTMLTableRowElement) doc.getElementById("r0")).getRowIndex());
        assertEquals(1, ((HTMLTableRowElement) doc.getElementById("r1")).getRowIndex());
        assertEquals(2, ((HTMLTableRowElement) doc.getElementById("r2")).getRowIndex());
        assertNull(outer.getRows().namedItem("nestedRow"));

        final HTMLTableElement freshTable = (HTMLTableElement) doc.createElement("table");
        final HTMLElement inserted = freshTable.insertRow(-1);
        assertEquals("TBODY", inserted.getParentNode().getNodeName());
        assertEquals(1, freshTable.getRows().getLength());
        assertThrows(DOMException.class, () -> freshTable.insertRow(5));
        freshTable.deleteRow(-1);
        assertEquals(0, freshTable.getRows().getLength());
        assertThrows(DOMException.class, () -> freshTable.deleteRow(0));

        // CDATASection.splitText must produce a CDATASection tail node.
        final CDATASection cdata = doc.createCDATASection("abcdef");
        doc.getBody().appendChild(cdata);
        final Text tail = cdata.splitText(3);
        assertInstanceOf(CDATASection.class, tail);
        assertEquals("abc", cdata.getData());
        assertEquals("def", tail.getData());
    }

    @Test
    public void utilityCollectionsAndSystemIdResolverEdgeCases() throws Exception {
        final SimpleArrayList<String> sal = new SimpleArrayList<>();
        sal.add("a");
        sal.add("b");
        sal.add("c");
        sal.add("d");
        sal.add("e");
        assertEquals(List.of("a", "b", "c", "d", "e"), sal);
        assertEquals(List.of("a", "b", "c", "d", "e").hashCode(), sal.hashCode());

        final List<List<String>> parts = sal.partition(3);
        assertEquals(3, parts.size());
        final List<String> iterated = new ArrayList<>();
        for (final List<String> part : parts) {
            iterated.addAll(part);
        }
        assertEquals(List.of("a", "b", "c", "d", "e"), iterated);
        assertEquals(List.of("c", "d"), parts.get(1));
        assertEquals(List.of("d"), parts.get(1).subList(1, 2));

        assertThrows(IllegalArgumentException.class, () -> new FastHashMap<>(8, Float.NaN));

        final FastNameSet nameSet = new FastNameSet();
        assertTrue(nameSet.add("Div"));
        assertFalse(nameSet.add("DIV"));
        assertTrue(nameSet.add("SPAN"));
        assertTrue(nameSet.contains("div"));
        assertTrue(nameSet.contains("span"));
        for (int i = 0; i < 64; i++) {
            assertTrue(nameSet.add("attr-" + i));
            assertTrue(nameSet.contains("ATTR-" + i));
        }

        assertEquals("http://example.com/dir%C2%A0name/file.html",
                SystemIdResolver.toURL("http://example.com/dir\u00A0name/file.html").toExternalForm());
        assertEquals("http://example.com/dir%C2%85name/file.html",
                SystemIdResolver.toURL("http://example.com/dir\u0085name/file.html").toExternalForm());
    }
}
