// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class GetMediaGrantRequest(
    public val participantSessionId: String,
    public val clientProtocolVersion: String,
    public val e2eePublicKey: String,
)

public data class MediaIceServer(
    public val urls: List<String>,
    public val username: String?,
    public val credential: String?,
) {
    override fun toString(): String = "MediaIceServer(urls=${urls.size}, credentials=REDACTED)"
}

public data class GetMediaGrantResponse(
    public val serverUrl: String,
    public val roomName: String,
    public val participantToken: String,
    public val expiresAt: String,
    public val e2eeEnvelope: String,
    public val iceServers: List<MediaIceServer>,
) {
    override fun toString(): String = "GetMediaGrantResponse(serverUrl=$serverUrl, credentials=REDACTED)"
}

public interface GetMediaGrantApi {
    public suspend fun getMediaGrant(
        battleId: String,
        request: GetMediaGrantRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): GetMediaGrantResponse
}
