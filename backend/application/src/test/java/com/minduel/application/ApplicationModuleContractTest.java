package com.minduel.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

final class ApplicationModuleContractTest {
    private static final String MAVEN_NAMESPACE = "http://maven.apache.org/POM/4.0.0";
    private static final Path MODULE_ROOT = Path.of("").toAbsolutePath().normalize();
    private static final List<String> EXPECTED_MODULE_ORDER = List.of(
            "common",
            "test-support",
            "identity",
            "consent",
            "profile",
            "assessment",
            "catalogue",
            "matchmaking",
            "battle",
            "progression",
            "safety",
            "privacy",
            "notification",
            "administration",
            "analytics",
            "audit",
            "application");

    @Test
    void applicationHasStandardSourceDirectoriesAndEntryPoint() {
        assertTrue(Files.isDirectory(MODULE_ROOT.resolve("src/main/java")));
        assertTrue(Files.isDirectory(MODULE_ROOT.resolve("src/main/resources")));
        assertTrue(Files.isDirectory(MODULE_ROOT.resolve("src/test/java")));
        assertTrue(Files.isRegularFile(MODULE_ROOT.resolve("src/main/java/com/minduel/MinduelApplication.java")));
    }

    @Test
    void parentDeclaresEveryModuleInDependencyOrder() throws Exception {
        Document parent = parse(MODULE_ROOT.resolve("../pom.xml"));
        NodeList nodes = parent.getElementsByTagNameNS(MAVEN_NAMESPACE, "module");
        List<String> actual = new ArrayList<>();
        for (int index = 0; index < nodes.getLength(); index++) {
            actual.add(nodes.item(index).getTextContent().trim());
        }
        assertEquals(EXPECTED_MODULE_ORDER, actual);
    }

    @Test
    void applicationIsTheOnlyExecutableSpringBootModule() throws Exception {
        int executableModules = 0;
        for (String module : EXPECTED_MODULE_ORDER) {
            Document modulePom = parse(MODULE_ROOT.resolve("../" + module + "/pom.xml"));
            NodeList plugins = modulePom.getElementsByTagNameNS(MAVEN_NAMESPACE, "artifactId");
            for (int index = 0; index < plugins.getLength(); index++) {
                if ("spring-boot-maven-plugin"
                        .equals(plugins.item(index).getTextContent().trim())) {
                    executableModules++;
                    assertEquals("application", module);
                }
            }
        }
        assertEquals(1, executableModules);
    }

    private static Document parse(Path path) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(path.toFile());
    }
}
