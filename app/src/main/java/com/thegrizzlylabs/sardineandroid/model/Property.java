package com.thegrizzlylabs.sardineandroid.model;

import com.thegrizzlylabs.sardineandroid.impl.SardineUtil;
import javax.xml.namespace.QName;
import javax.xml.parsers.ParserConfigurationException;
import org.simpleframework.xml.Namespace;
import org.simpleframework.xml.Root;
import org.simpleframework.xml.convert.Converter;
import org.simpleframework.xml.stream.InputNode;
import org.simpleframework.xml.stream.OutputNode;
import org.w3c.dom.DOMException;
import org.w3c.dom.Element;

@Namespace(prefix = "D", reference = "DAV:")
@Root(strict = false)
/* loaded from: classes2.dex */
public class Property {
    private Element property;

    public static class PropertyConverter implements Converter<Property> {
        /* renamed from: read, reason: merged with bridge method [inline-methods] */
        public Property m282read(InputNode inputNode) throws Exception {
            Property property = new Property();
            InputNode next = inputNode.getNext();
            if (next == null) {
                return property;
            }
            QName qName = new QName(next.getReference(), next.getName(), next.getPrefix());
            try {
                Element elementCreateElementNS = SardineUtil.DOCUMENT_BUILDER_FACTORY.newDocumentBuilder().newDocument().createElementNS(qName.getNamespaceURI(), qName.getPrefix() + ":" + qName.getLocalPart());
                elementCreateElementNS.setTextContent(next.getValue());
                property.setProperty(elementCreateElementNS);
                return property;
            } catch (ParserConfigurationException e2) {
                throw new RuntimeException(e2.getMessage(), e2);
            }
        }

        public Property read(InputNode inputNode) throws Exception {
            return m282read(inputNode);
        }

        public void write(OutputNode outputNode, Property property) throws Exception {
            Element element = property.property;
            OutputNode child = outputNode.getChild(element.getNodeName());
            child.getNamespaces().setReference(element.getNamespaceURI(), element.getPrefix());
            child.setValue(element.getTextContent());
            child.commit();
        }
    }

    public Element getProperty() {
        return this.property;
    }

    public void setProperty(Element element) {
        this.property = element;
    }
}
