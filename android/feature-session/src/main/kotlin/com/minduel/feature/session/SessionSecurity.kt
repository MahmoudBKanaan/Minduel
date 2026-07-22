package com.minduel.feature.session

enum class SessionPlatform {
    ANDROID,
    WEB,
    UNKNOWN,
}

data class ActiveSession(
    val sessionId: String,
    val deviceDisplayName: String,
    val platform: SessionPlatform,
    val current: Boolean,
    val createdAtUtc: String,
    val lastActiveAtUtc: String,
) {
    init {
        require(sessionId.isNotBlank())
        require(deviceDisplayName.isNotBlank())
        require(createdAtUtc.endsWith("Z"))
        require(lastActiveAtUtc.endsWith("Z"))
    }
}

data class TerminateSessionCommand(
    val sessionId: String,
    val clientCommandId: String,
) {
    init {
        require(sessionId.isNotBlank())
        require(clientCommandId.isNotBlank())
    }
}

enum class SessionTerminationStatus {
    ACCEPTED,
    ALREADY_TERMINATED,
    NOT_FOUND,
}

data class SessionTerminationReceipt(
    val sessionId: String,
    val clientCommandId: String,
    val status: SessionTerminationStatus,
    val effectiveAtUtc: String,
) {
    init {
        require(sessionId.isNotBlank())
        require(clientCommandId.isNotBlank())
        require(effectiveAtUtc.endsWith("Z"))
    }
}

enum class SecurityEventType {
    NEW_SESSION,
    SESSION_TERMINATED,
    CREDENTIAL_CHANGED,
    AUTHENTICATION_REJECTED,
}

data class RecentSecurityEvent(
    val eventId: String,
    val type: SecurityEventType,
    val occurredAtUtc: String,
    val messageKey: String,
) {
    init {
        require(eventId.isNotBlank())
        require(occurredAtUtc.endsWith("Z"))
        require(messageKey.isNotBlank())
    }
}

data class SessionSecurityDashboard(
    val activeSessions: List<ActiveSession>,
    val recentEvents: List<RecentSecurityEvent>,
) {
    init {
        require(activeSessions.map { it.sessionId }.distinct().size == activeSessions.size)
        require(activeSessions.count(ActiveSession::current) <= 1)
        require(recentEvents.map { it.eventId }.distinct().size == recentEvents.size)
    }
}
