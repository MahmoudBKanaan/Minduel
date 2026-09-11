package com.minduel.privacy.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Generated("minduel-openapi-contract")
public record RequestExportRequest(
        @NotNull Format format, @NotBlank @Size(max = 4096) String recentAuthenticationToken) {
    public enum Format {
        JSON_ZIP
    }
}
