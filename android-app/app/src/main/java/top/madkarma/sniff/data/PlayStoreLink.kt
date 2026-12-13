package top.madkarma.sniff.data

import androidx.core.net.toUri

private val LINK_PATTERN = Regex("(?:https?|market)://\\S+", RegexOption.IGNORE_CASE)
private val LINK_TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ')', ']', '>', '"', '\'')
private val DETAILS_PATH = listOf("store", "apps", "details")

/**
 * Returns the package ID of a Google Play link, such as
 * https://play.google.com/store/apps/details?id=com.discord&hl=en, or the trimmed input otherwise.
 * Some links carry the app's title after "details", as in
 * /store/apps/details/Discord?id=com.discord.
 */
fun packageIdFromInput(input: String): String {
    val text = input.trim()
    val uri = text.toUri()

    val playLink =
        when (uri.scheme?.lowercase()) {
            "http",
            "https" ->
                uri.host.equals("play.google.com", ignoreCase = true) &&
                    isDetailsPath(uri.pathSegments)

            "market" -> uri.host == "details"
            else -> false
        }

    return if (playLink) uri.getQueryParameter("id")?.trim() ?: text else text
}

private fun isDetailsPath(segments: List<String>): Boolean =
    segments.size in DETAILS_PATH.size..DETAILS_PATH.size + 1 &&
        segments.take(DETAILS_PATH.size) == DETAILS_PATH

/**
 * Prepares text shared from another app, such as "Foo on Google Play: https://play.google.com/…",
 * for the package field. Returns the package ID of its first link, or the trimmed text without one.
 */
fun packageInputFromSharedText(text: String): String {
    val link = LINK_PATTERN.find(text)?.value?.trimEnd(*LINK_TRAILING_PUNCTUATION)
    return packageIdFromInput(link ?: text)
}
