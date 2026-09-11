package com.minduel.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Path;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

final class BackendParentPomContractTest {
    private static final String MAVEN_NAMESPACE = "http://maven.apache.org/POM/4.0.0";
    private static Document pom;

    @BeforeAll
    static void readParentPom() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        pom = factory.newDocumentBuilder().parse(Path.of("pom.xml").toFile());
    }

    @Test
    void declaresRequiredParentCoordinates() {
        Element project = pom.getDocumentElement();

        assertEquals("com.minduel", directText(project, "groupId"));
        assertEquals("minduel-parent", directText(project, "artifactId"));
        assertEquals("0.1.0", directText(project, "version"));
        assertEquals("pom", directText(project, "packaging"));
    }

    @Test
    void pinsJavaReleaseTo25() {
        Element properties = only("properties", pom.getDocumentElement());

        assertEquals("25", directText(properties, "java.version"));
        assertEquals("${java.version}", directText(properties, "maven.compiler.release"));
    }

    @Test
    void importsExactlyPinnedSpringBootDependencyManagement() {
        Element properties = only("properties", pom.getDocumentElement());
        Element dependencyManagement = only("dependencyManagement", pom.getDocumentElement());
        Element dependencies = only("dependencies", dependencyManagement);
        Element dependency = only("dependency", dependencies);

        assertEquals("4.1.0", directText(properties, "spring-boot.version"));
        assertEquals("org.springframework.boot", directText(dependency, "groupId"));
        assertEquals("spring-boot-dependencies", directText(dependency, "artifactId"));
        assertEquals("${spring-boot.version}", directText(dependency, "version"));
        assertEquals("pom", directText(dependency, "type"));
        assertEquals("import", directText(dependency, "scope"));
    }

    private static Element only(String localName, Element parent) {
        NodeList matches = parent.getElementsByTagNameNS(MAVEN_NAMESPACE, localName);
        assertEquals(1, matches.getLength(), () -> "Expected exactly one " + localName);
        return (Element) matches.item(0);
    }

    private static String directText(Element parent, String localName) {
        NodeList children = parent.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            if (children.item(index) instanceof Element child
                    && MAVEN_NAMESPACE.equals(child.getNamespaceURI())
                    && localName.equals(child.getLocalName())) {
                return child.getTextContent().trim();
            }
        }
        assertNotNull(null, () -> "Missing direct child " + localName);
        return "";
    }
}
