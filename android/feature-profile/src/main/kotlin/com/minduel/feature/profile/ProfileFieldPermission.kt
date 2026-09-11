package com.minduel.feature.profile

data class ProfileFieldPermission(
    val visible: Boolean,
    val permittedForMatching: Boolean,
)

object ProtectedAttributePolicy {
    fun matchingPermission() = ProfileFieldPermission(false, false)
}
