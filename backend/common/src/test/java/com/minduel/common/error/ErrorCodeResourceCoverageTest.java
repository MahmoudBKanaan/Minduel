package com.minduel.common.error;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

final class ErrorCodeResourceCoverageTest {
    @Test
    void everyErrorCodeExistsInContractAndEveryLocalisationCatalogue() throws Exception {
        Path root = repositoryRoot();
        String openApi = Files.readString(root.resolve("contracts/openapi/components/problems.yaml"));
        Set<String> englishAndroid = androidNames(root.resolve("android/core-common/src/main/res/values/strings.xml"));
        Set<String> arabicAndroid =
                androidNames(root.resolve("android/core-common/src/main/res/values-ar/strings.xml"));
        Set<String> englishAdmin = jsonKeys(root.resolve("admin-web/src/i18n/en/errors.json"));
        Set<String> arabicAdmin = jsonKeys(root.resolve("admin-web/src/i18n/ar/errors.json"));

        for (ErrorCode code : ErrorCode.values()) {
            String key = code.localisationKey();
            String androidKey = key.replace('.', '_');
            assertTrue(
                    Pattern.compile("(?m)^  " + Pattern.quote(code.name()) + ":$")
                            .matcher(openApi)
                            .find(),
                    () -> code.name() + " missing from OpenAPI problem catalogue");
            assertTrue(
                    openApi.contains("localisationKey: " + key), () -> key + " missing from OpenAPI problem catalogue");
            assertTrue(englishAndroid.contains(androidKey), () -> androidKey + " missing from English Android");
            assertTrue(arabicAndroid.contains(androidKey), () -> androidKey + " missing from Arabic Android");
            assertTrue(englishAdmin.contains(key), () -> key + " missing from English admin");
            assertTrue(arabicAdmin.contains(key), () -> key + " missing from Arabic admin");
        }
    }

    private Set<String> androidNames(Path path) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        NodeList strings = factory.newDocumentBuilder().parse(path.toFile()).getElementsByTagName("string");
        Set<String> names = new HashSet<>();
        for (int index = 0; index < strings.getLength(); index++)
            names.add(((Element) strings.item(index)).getAttribute("name"));
        return names;
    }

    private Set<String> jsonKeys(Path path) throws Exception {
        Matcher matcher = Pattern.compile("(?m)^\\s*\"([^\"]+)\"\\s*:").matcher(Files.readString(path));
        Set<String> keys = new HashSet<>();
        while (matcher.find()) keys.add(matcher.group(1));
        return keys;
    }

    private Path repositoryRoot() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (int depth = 0; depth < 8; depth++) {
            if (Files.exists(current.resolve("contracts/openapi/components/problems.yaml"))) return current;
            if (current.getParent() != null) current = current.getParent();
        }
        throw new IllegalStateException("Minduel repository root not found");
    }
}
