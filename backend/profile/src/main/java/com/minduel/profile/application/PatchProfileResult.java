package com.minduel.profile.application;

public record PatchProfileResult(GetProfileResult profile, long version) {}
