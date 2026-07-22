package com.minduel.catalogue.api.model;

import jakarta.annotation.Generated;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetCompetitionRequest(UUID competitionVersionId, Language language) {
    public enum Language {
        en,
        ar
    }
}
