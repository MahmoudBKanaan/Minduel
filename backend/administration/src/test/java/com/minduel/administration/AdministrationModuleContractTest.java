package com.minduel.administration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

final class AdministrationModuleContractTest {
    private static final String MAVEN_NAMESPACE = "http://maven.apache.org/POM/4.0.0";
    private static final Path MODULE_ROOT = Path.of("").toAbsolutePath().normalize();

    @Test
    void standardMavenSourceDirectoriesExist() {
        assertTrue(Files.isDirectory(MODULE_ROOT.resolve("src/main/java")));
        assertTrue(Files.isDirectory(MODULE_ROOT.resolve("src/main/resources")));
        assertTrue(Files.isDirectory(MODULE_ROOT.resolve("src/test/java")));
    }

    @Test
    void moduleHasRequiredIdentityAndParent() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Document pom = factory.newDocumentBuilder()
                .parse(MODULE_ROOT.resolve("pom.xml").toFile());
        Element project = pom.getDocumentElement();
        Element parent = directChild(project, "parent");

        assertEquals("minduel-administration", directText(project, "artifactId"));
        assertEquals("com.minduel", directText(parent, "groupId"));
        assertEquals("minduel-parent", directText(parent, "artifactId"));
        assertEquals("0.1.0", directText(parent, "version"));
        assertEquals("../pom.xml", directText(parent, "relativePath"));
    }

    private static Element directChild(Element parent, String localName) {
        NodeList children = parent.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            if (children.item(index) instanceof Element child
                    && MAVEN_NAMESPACE.equals(child.getNamespaceURI())
                    && localName.equals(child.getLocalName())) {
                return child;
            }
        }
        throw new AssertionError("Missing direct child " + localName);
    }

    private static String directText(Element parent, String localName) {
        return directChild(parent, localName).getTextContent().trim();
    }
}
