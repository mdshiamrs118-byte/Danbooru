package com.rs118.danbooru

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Variant(
    val type: String = "",
    val url: String = "",
)

@Serializable
data class MediaAsset(val variants: List<Variant>? = null)

@Serializable
data class Post(
    val id: Long,
    val rating: String = "g",
    @SerialName("image_width") val width: Int = 1,
    @SerialName("image_height") val height: Int = 1,
    @SerialName("file_ext") val ext: String = "",
    @SerialName("file_url") val fileUrl: String? = null,
    @SerialName("large_file_url") val largeUrl: String? = null,
    @SerialName("preview_file_url") val previewUrl: String? = null,
    @SerialName("tag_string_artist") val artist: String = "",
    @SerialName("tag_string_character") val character: String = "",
    @SerialName("tag_string_copyright") val copyright: String = "",
    @SerialName("tag_string_general") val general: String = "",
    @SerialName("tag_string_meta") val meta: String = "",
    val score: Int = 0,
    @SerialName("media_asset") val media: MediaAsset? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("file_size") val fileSize: Long = 0,
    val source: String = "",
    @SerialName("fav_count") val favCount: Int = 0,
    @SerialName("up_score") val up: Int = 0,
    @SerialName("down_score") val down: Int = 0,
    @SerialName("uploader_id") val uploaderId: Long = 0,
    @SerialName("is_deleted") val deleted: Boolean = false,
    @SerialName("is_banned") val banned: Boolean = false,
    @SerialName("is_pending") val pending: Boolean = false,
    @SerialName("is_flagged") val flagged: Boolean = false,
)

private val imageExts = setOf("jpg", "jpeg", "png", "gif", "webp", "avif")
private val videoExts = setOf("mp4", "webm")

private fun String.fileExt() = substringBefore('?').substringAfterLast('.', "").lowercase()

/** Where to play it from. Animated "ugoira" posts are a zip, so their video sample is used. */
val Post.videoUrl: String?
    get() = when {
        ext.lowercase() in videoExts -> fileUrl ?: largeUrl
        ext.lowercase() == "zip" -> largeUrl?.takeIf { it.fileExt() in videoExts }
        else -> null
    }

val Post.isVideo: Boolean get() = videoUrl != null

/** What a download fetches, and the file type it ends up as. */
val Post.downloadUrl: String? get() = if (isVideo) videoUrl else fileUrl ?: largeUrl
val Post.downloadExt: String
    get() = if (isVideo) downloadUrl.orEmpty().fileExt().ifBlank { "mp4" } else ext.ifBlank { "jpg" }

/** 0:07, 12:30, 1:02:05 */
fun formatTime(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    val mmss = "${s / 60 % 60}".padStart(if (s >= 3600) 2 else 1, '0') + ":" + "${s % 60}".padStart(2, '0')
    return if (s >= 3600) "${s / 3600}:$mmss" else mmss
}

/** The grid picture, sized by the Preview quality setting; a missing size falls back to the nearest one. */
val Post.gridUrl: String?
    get() {
        val v = media?.variants.orEmpty()
        val order = when (AppSettings.previewQuality) {
            0 -> listOf("180x180", "360x360", "720x720")
            1 -> listOf("360x360", "720x720", "180x180")
            3 -> listOf("sample", "720x720", "360x360")
            else -> listOf("720x720", "360x360", "180x180")
        }
        return order.firstNotNullOfOrNull { t -> v.firstOrNull { it.type == t }?.url }
            // a video's large file is the video itself, which can't be shown as a picture
            ?: if (isVideo) previewUrl else largeUrl ?: previewUrl
    }

val Post.detailUrl: String?
    get() = when {
        isVideo -> gridUrl
        ext.lowercase() == "gif" -> fileUrl ?: largeUrl ?: gridUrl   // the original is the one that moves
        else -> largeUrl ?: fileUrl ?: gridUrl
    }

val Post.usable: Boolean get() = (ext in imageExts || isVideo) && gridUrl != null && !Blocklist.blocks(this)

val Post.ratio: Float get() = (width.toFloat() / height.coerceAtLeast(1)).coerceIn(0.4f, 2.5f)

val Post.title: String
    get() = artist.substringBefore(' ')
        .ifBlank { character.substringBefore(' ') }
        .ifBlank { copyright.substringBefore(' ') }
        .replace('_', ' ')
        .ifBlank { "Post $id" }

private val idPatterns = listOf(
    Regex("""#\s*(\d+)"""),                                    // #123
    Regex("""id:\s*(\d+)""", RegexOption.IGNORE_CASE),          // id:123
    Regex("""(\d{5,})"""),                                      // 12717089 (shorter numbers can be tags, e.g. a year)
    Regex("""(?:https?://)?(?:\w+\.)?donmai\.us/posts/(\d+)(?:[/?#.].*)?""", RegexOption.IGNORE_CASE),
)

/** A search for one post (number, #number or post link) as "id:number"; anything else unchanged. */
fun asPostQuery(query: String): String {
    val q = query.trim()
    val id = idPatterns.firstNotNullOfOrNull { it.matchEntire(q)?.groupValues?.get(1) }
    return if (id != null) "id:$id" else q
}

/**
 * Copies [input] to [output], reporting the bytes written so far at most every 100 ms,
 * and once more at the end.
 */
fun copyWithProgress(
    input: java.io.InputStream,
    output: java.io.OutputStream,
    clock: () -> Long = System::currentTimeMillis,
    onProgress: (Long) -> Unit,
) {
    val buffer = ByteArray(16 * 1024)
    var done = 0L
    var reportedAt = 0L
    var reported = -1L
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        output.write(buffer, 0, n)
        done += n
        val now = clock()
        if (now - reportedAt >= 100) { reportedAt = now; reported = done; onProgress(done) }
    }
    if (reported != done) onProgress(done)
}

/** 850 B, 850 KB, 1.2 MB */
fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
}

/**
 * [query] limited to the ratings in [shown] (letters of g s q e), so hidden posts are not even sent.
 * A rating filter does not count toward Danbooru's tag limit.
 */
fun withRatings(query: String, shown: String): String {
    val wanted = "gsqe".filter { it in shown }
    val own = query.split(' ').any { it.removePrefix("-").startsWith("rating:") || it.startsWith("id:") }
    if (wanted.isEmpty() || wanted.length == 4 || own) return query
    return "$query rating:${wanted.toList().joinToString(",")}".trim()
}

private fun counted(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"

/** For a number that may mix images and videos: "1 item", "5 items" */
fun itemCount(n: Int) = counted(n, "item")

/** "5 images", "2 videos", or "7 items" when [posts] has both. */
fun mediaCount(posts: List<Post>): String {
    val videos = posts.count { it.isVideo }
    return counted(posts.size, if (videos == 0) "image" else if (videos == posts.size) "video" else "item")
}

fun String.tagList(): List<String> = split(' ').filter { it.isNotBlank() }

val Post.ratingName: String
    get() = when (rating) { "g" -> "General"; "s" -> "Sensitive"; "q" -> "Questionable"; "e" -> "Explicit"; else -> rating }

val Post.statusName: String
    get() = when { deleted -> "Deleted"; banned -> "Banned"; pending -> "Pending"; flagged -> "Flagged"; else -> "Active" }

fun Post.sizeText(): String {
    val size = if (fileSize >= 1048576) String.format(java.util.Locale.US, "%.2f MB", fileSize / 1048576.0)
    else String.format(java.util.Locale.US, "%.1f KB", fileSize / 1024.0)
    return "$size .$ext (${width}x$height)"
}

fun Post.dateText(): String = runCatching {
    val ms = java.time.OffsetDateTime.parse(createdAt).toInstant().toEpochMilli()
    android.text.format.DateUtils.getRelativeTimeSpanString(
        ms, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
    ).toString()
}.getOrDefault(createdAt)

@Serializable
data class TagSuggestion(
    val label: String = "",
    val value: String = "",
    val category: Int = 0,
    @SerialName("post_count") val postCount: Long = 0,
)

@Serializable
data class TagRow(
    val name: String = "",
    val category: Int = 0,
    @SerialName("post_count") val postCount: Long = 0,
    @SerialName("is_deprecated") val deprecated: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
)
