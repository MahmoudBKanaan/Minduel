package com.minduel.feature.consent

import java.time.Instant

/**
 * Public policy document suitable for client cache (KB consent). Must not include private evidence,
 * account identifiers, or non-public moderation material.
 */
data class PublicPolicyDocument(
    val type: String,
    val version: String,
    val title: String,
    val body: String,
    val mandatory: Boolean,
    val publishedAt: Instant,
    val contentHash: String,
    val language: String,
) {
    init {
        require(type.isNotBlank()) { "type required" }
        require(version.isNotBlank()) { "version required" }
        require(title.isNotBlank()) { "title required" }
        require(body.isNotBlank()) { "body required" }
        require(contentHash.matches(Regex("[0-9a-f]{64}"))) { "contentHash must be lowercase SHA-256" }
        require(language == "en" || language == "ar") { "language must be en or ar" }
    }
}
