package com.minduel.feature.auth

public enum class ExternalCredentialKind { GOOGLE, PASSKEY }

/** Boundary implemented by Credential Manager in production and a deterministic adapter in local profiles. */
public interface ExternalCredentialAdapter {
    public suspend fun assertion(
        kind: ExternalCredentialKind,
        nonce: String,
    ): String
}

public class LocalDeterministicCredentialAdapter(
    private val enabled: Boolean,
) : ExternalCredentialAdapter {
    override suspend fun assertion(
        kind: ExternalCredentialKind,
        nonce: String,
    ): String {
        check(enabled) { "External identity is not configured for this build profile" }
        require(nonce.matches(Regex("[0-9a-fA-F-]{36}")))
        return "minduel-local:${kind.name.lowercase()}:$nonce"
    }
}
