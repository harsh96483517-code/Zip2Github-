package com.githubhub.pro.domain

object ZipSafety {
    /** Returns a clean relative path or null if the entry is unsafe (zip-slip, absolute, drive letters, control chars). */
    fun safePath(name: String): String? {
        if (name.isEmpty() || name.any { it.code < 32 }) return null
        if (name.contains('\\')) return null
        if (name.startsWith("/") || Regex("^[A-Za-z]:").containsMatchIn(name)) return null
        val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }
    fun isMacJunk(path: String) = path.startsWith("__MACOSX/") || path.endsWith(".DS_Store")
}

object GitHash {
    /** Git blob object id: sha1("blob <size>\u0000" + content). Same id on GitHub means the file is unchanged. */
    fun blobSha(bytes: ByteArray): String {
        val md = java.security.MessageDigest.getInstance("SHA-1")
        md.update("blob ${bytes.size}\u0000".toByteArray()); md.update(bytes)
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
