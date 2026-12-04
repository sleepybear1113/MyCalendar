package cn.sleepystar.mycalendar.ui.navigation

import java.net.URI
import java.net.URLDecoder
import java.time.LocalDate

/** Only known routes reach NavController; fragments identify PendingIntents, not destinations. */
internal fun parseAppDeepLink(value: String?): String? = runCatching {
    val uri = URI(value ?: return null)
    if (uri.scheme != "mycalendar" || uri.userInfo != null || uri.port != -1) return null
    val path = listOf(uri.host ?: return null) + uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
    val query = uri.rawQuery?.split('&')?.filter { it.isNotEmpty() }?.associate {
        val pair = it.split('=', limit = 2)
        URLDecoder.decode(pair[0], "UTF-8") to URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
    }.orEmpty()
    appRoute(path, query)
}.getOrNull()

private fun appRoute(path: List<String>, query: Map<String, String>): String? {
    fun dated(base: String, key: String): String? {
        if (query.keys.any { it != key }) return null
        val value = query[key]?.takeIf { it.isNotBlank() } ?: return base
        val date = runCatching { LocalDate.parse(value) }.getOrNull() ?: return null
        if (date.year !in 1..9999) return null
        return "$base?$key=$date"
    }
    fun positiveId(value: String): Long? = value.toLongOrNull()?.takeIf { it > 0 }
    return when {
        path == listOf("home") -> dated("home", "date")
        path == listOf("agenda") || path == listOf("settings") -> path.single().takeIf { query.isEmpty() }
        path.size == 3 && path.take(2) == listOf("event", "detail") ->
            positiveId(path[2])?.let { dated("event/detail/$it", "occurrenceDate") }
        path == listOf("event", "edit") -> {
            if (query.keys.any { it !in setOf("eventId", "selectedDate") }) return null
            val id = query["eventId"]?.toLongOrNull() ?: if ("eventId" in query) return null else 0L
            if (id < 0) return null
            val base = appRoute(listOf("home"), query.filterKeys { it == "selectedDate" }.mapKeys { "date" }) ?: return null
            "event/edit?eventId=$id" + base.substringAfter('?', "").replace("date=", "selectedDate=").let { if (it.isEmpty()) "" else "&$it" }
        }
        path.size == 3 && path.take(2) == listOf("widget", "config") ->
            path[2].toIntOrNull()?.takeIf { it > 0 && query.isEmpty() }?.let { "widget/config/$it" }
        // Upgrade compatibility: old widget links overwrote their actual route with an identity.
        path.size >= 3 && path[0] == "widget" && path[1].toIntOrNull()?.let { it > 0 } == true -> when {
            path.size == 3 && path[2] == "root" -> "home"
            path.size == 4 && path[2] == "date" -> appRoute(listOf("home"), mapOf("date" to path[3]))
            path.size == 5 && path[2] == "event" -> appRoute(listOf("event", "detail", path[3]), mapOf("occurrenceDate" to path[4]))
            else -> null
        }
        // Notifications from previous versions used the same identity-as-route pattern.
        path.size == 3 && path[0] == "event" && positiveId(path[1]) != null ->
            appRoute(listOf("event", "detail", path[1]), mapOf("occurrenceDate" to path[2]))
        else -> null
    }
}
