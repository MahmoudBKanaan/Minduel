package com.minduel.profile.domain;

import com.minduel.profile.infrastructure.validation.ProfileTextValidator;

public final class ProfileTextRules {
    private ProfileTextRules() {}

    public static String normalizeAlias(String value) {
        return Alias.of(value).display();
    }

    public static String canonicalAlias(String alias) {
        return Alias.of(alias).canonical();
    }

    public static String normalizeBio(String value) {
        return ProfileTextValidator.requireValidBio(value);
    }
}
