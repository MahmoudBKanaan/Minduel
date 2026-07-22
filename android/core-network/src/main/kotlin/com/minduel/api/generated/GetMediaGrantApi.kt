// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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
