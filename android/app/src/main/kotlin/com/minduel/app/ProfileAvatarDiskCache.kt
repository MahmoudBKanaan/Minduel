package com.minduel.app

import java.io.File

/** Bounded cache for immutable avatar responses. */
internal class ProfileAvatarDiskCache(
    cacheDirectory: File,
) {
    private val directory = File(cacheDirectory, "profile-avatars")

    fun read(id: String): ByteArray? {
        val file = fileFor(id)
        if (!file.isFile) return null
        file.setLastModified(System.currentTimeMillis())
        return file.readBytes()
    }

    fun write(id: String, bytes: ByteArray) {
        if (bytes.isEmpty() || bytes.size > MAX_ENTRY_BYTES) return
        directory.mkdirs()
        val target = fileFor(id)
        val temporary = File(directory, "${target.name}.tmp")
        temporary.writeBytes(bytes)
        if (!temporary.renameTo(target)) {
            target.writeBytes(bytes)
            temporary.delete()
        }
        prune()
    }

    private fun prune() {
        val files = directory.listFiles()?.filter(File::isFile)?.sortedByDescending(File::lastModified).orEmpty()
        var retainedBytes = 0L
        files.forEach { file ->
            retainedBytes += file.length()
            if (retainedBytes > MAX_CACHE_BYTES) file.delete()
        }
    }

    private fun fileFor(id: String): File {
        val safeId = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(96)
        require(safeId.isNotBlank()) { "Avatar identifier is invalid" }
        return File(directory, "$safeId.image")
    }

    private companion object {
        const val MAX_ENTRY_BYTES = 4 * 1024 * 1024
        const val MAX_CACHE_BYTES = 32L * 1024L * 1024L
    }
}
