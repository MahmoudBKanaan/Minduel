// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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
)
public data class GetMediaGrantResponse(
    public val serverUrl: String,
    public val roomName: String,
    public val participantToken: String,
    public val expiresAt: String,
    public val e2eeEnvelope: String,
    public val iceServers: List<MediaIceServer>,
)
public interface GetMediaGrantApi {
    public suspend fun getMediaGrant(
        battleId: String,
        request: GetMediaGrantRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): GetMediaGrantResponse
}
