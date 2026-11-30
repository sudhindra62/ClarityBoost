package com.clarityboost.app.data.repository

/**
 * Enforces the Zero-Image-Egress allowlist on all Firestore `processing_history` writes.
 *
 * Only non-image operational, billing, and status fields are permitted. Any image URI,
 * local path, cloud storage URL, media dimensions, byte size, nested collection, or
 * unrecognized key is stripped before reaching Firestore.
 */
object FirestoreMetadataSanitizer {

    val ALLOWED_REMOTE_JOB_FIELDS: Set<String> = setOf(
        "jobId",
        "userId",
        "fileType",
        "enhancementType",
        "status",
        "progress",
        "errorMessage",
        "createdAt",
        "completedAt",
        "updatedAt",
        "creditsUsed",
        "creditBucket",
        "creditRefunded",
        "refundedAt",
        "refundBucket",
        "isDeleted",
        "isFavorited",
        "isLocalJob",
        "rewardToken",
        "freePassReason"
    )

    private val SENSITIVE_URI_OR_PATH_REGEX = Regex(
        pattern = "(content://\\S+|file://\\S+|https?://firebasestorage\\.googleapis\\.com\\S*|data:image/\\S+|/(?:storage|sdcard|data|mnt)/\\S+)",
        option = RegexOption.IGNORE_CASE
    )

    fun containsSensitiveMediaReference(value: String): Boolean {
        return SENSITIVE_URI_OR_PATH_REGEX.containsMatchIn(value)
    }

    fun redactSensitivePaths(text: String): String {
        return SENSITIVE_URI_OR_PATH_REGEX.replace(text, "[REDACTED_LOCAL_MEDIA]")
    }

    /**
     * Returns an immutable Map containing only allowlisted operational fields with safe values.
     */
    fun sanitizeJobMap(raw: Map<String, Any>): Map<String, Any> {
        val sanitized = linkedMapOf<String, Any>()
        for ((key, value) in raw) {
            if (key !in ALLOWED_REMOTE_JOB_FIELDS) continue
            when (value) {
                is Map<*, *>, is Iterable<*>, is Array<*> -> continue
                is String -> {
                    sanitized[key] = if (key == "errorMessage") {
                        redactSensitivePaths(value)
                    } else if (containsSensitiveMediaReference(value)) {
                        continue
                    } else {
                        value
                    }
                }
                else -> sanitized[key] = value
            }
        }
        return sanitized
    }
}
