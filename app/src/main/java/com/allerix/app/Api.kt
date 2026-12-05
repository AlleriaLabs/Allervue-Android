package com.allerix.app

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import java.net.URLEncoder
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class TranscodeInfo(val url: String, val sessionId: String)

/** What the player will actually do for this video on this phone. */
data class PlaybackPlan(val url: String, val hls: Boolean, val transcoding: Boolean, val sessionId: String, val label: String)

object Api {
    const val SERVER = "https://www.alleriafilmotheque.fyi"
    var base = SERVER
    var token = ""
    var userId = ""
    var username = ""

    /** Optional: URL that receives show requests as JSON (e.g. a Discord webhook). Empty = use the share sheet. */
    const val REQUEST_WEBHOOK = ""

    /** Your jfa-go address (e.g. https://jfa.example.com). Empty = hide the "account portal" buttons. */
    const val JFA_URL = "https://flixregister.alleriafilmotheque.fyi"
    const val ACCOUNT_URL = "$JFA_URL/my/account"
    const val RESET_PASSWORD_URL = "$JFA_URL/my/account/password/reset"

    private val http = OkHttpClient()
    private val loginBackgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    @Volatile private var recommendationReasonsUserId: String = ""
    @Volatile private var recommendationReasons: Map<String, String> = emptyMap()

    /** Per-account, in-memory explanations for the current personalized Home shelf. */
    fun personalizedReason(itemId: String): String? =
        recommendationReasons.takeIf { recommendationReasonsUserId == userId }?.get(itemId)


    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("allerix", Context.MODE_PRIVATE)
        val savedServer = p.getString("server", null)
        base = if (savedServer == null || savedServer == "https://flix.alleriafilmotheque.fyi") SERVER else savedServer
        if (savedServer == null || savedServer == "https://flix.alleriafilmotheque.fyi") {
            token = ""
            userId = ""
            username = ""
            save(ctx)
        }
        token = p.getString("token", "") ?: ""
        userId = p.getString("user", "") ?: ""
        username = p.getString("username", "") ?: ""
    }

    private fun save(ctx: Context) = ctx.getSharedPreferences("allerix", Context.MODE_PRIVATE).edit()
        .putString("server", base).putString("token", token).putString("user", userId).putString("username", username).apply()

    fun logout(ctx: Context) { token = ""; userId = ""; username = ""; recommendationReasonsUserId = ""; recommendationReasons = emptyMap(); save(ctx); SeerrApi.disconnect(ctx) }

    fun normalize(raw: String): String {
        var s = raw.trim().trimEnd('/')
        if (s.isNotEmpty() && !s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        return s
    }

    fun setServer(ctx: Context, raw: String) { base = normalize(raw); save(ctx) }

    /** Checks a server URL without logging in; returns "Name (vX.Y.Z)". */
    suspend fun ping(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(normalize(url) + "/System/Info/Public").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            val info = json.decodeFromString<PublicInfo>(r.body?.string().orEmpty())
            "${info.name} (v${info.version})"
        }
    }

    fun authHeader(): String = auth()

    private fun auth(): String {
        val s = "MediaBrowser Client=\"Allervue\", Device=\"Android\", DeviceId=\"allervue-android\", Version=\"1.0\""
        return if (token.isNotEmpty()) "$s, Token=\"$token\"" else s
    }

    private suspend fun call(method: String, path: String, body: String? = null): String =
        withContext(Dispatchers.IO) {
            val rb = if (method == "GET") null
            else (body ?: "").toRequestBody("application/json".toMediaType())
            val req = Request.Builder().url(base + path).header("Authorization", auth())
                .method(method, rb).build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        }

    suspend fun login(ctx: Context, user: String, pw: String) {
        token = ""
        val body = buildJsonObject { put("Username", user); put("Pw", pw) }.toString()
        val r = json.decodeFromString<AuthResult>(call("POST", "/Users/AuthenticateByName", body))
        token = r.token; userId = r.user.id; username = user
        save(ctx)
        // Request-service authentication is optional and must never delay the
        // primary Jellyfin login or first Home render. Connect in the background.
        loginBackgroundScope.launch {
            runCatching { SeerrApi.login(ctx.applicationContext, user, pw) }
        }
    }

    // ---- account ----
    /**
     * Request a reset PIN through jfa-go's public User Page endpoint.
     * This is intentionally not Jellyfin's /Users/ForgotPassword endpoint:
     * jfa-go owns the email/contact lookup and sends the reset PIN itself.
     */
    suspend fun requestPasswordReset(address: String) = withContext(Dispatchers.IO) {
        val encodedAddress = URLEncoder.encode(address.trim(), "UTF-8").replace("+", "%20")
        val request = Request.Builder()
            .url(JFA_URL.trimEnd('/') + "/my/password/reset/" + encodedAddress)
            .post(ByteArray(0).toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error(when (response.code) {
                    400 -> "Enter a valid username, email, or linked contact address."
                    404 -> "Password recovery is unavailable at the account portal. Contact support."
                    else -> "Couldn't request a reset PIN (HTTP ${response.code}). Please try again."
                })
            }
        }
    }

    suspend fun redeemPin(pin: String): PinResult {
        val body = buildJsonObject { put("Pin", pin) }.toString()
        return json.decodeFromString(call("POST", "/Users/ForgotPassword/Pin", body))
    }

    /** Complete a JFA-Go password reset. The reset PIN is issued by the Jellyfin/JFA-Go reset flow. */
    suspend fun setPasswordWithResetPin(pin: String, newPassword: String) = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("pin", pin.trim())
            put("password", newPassword)
        }.toString()
        val req = Request.Builder()
            .url(JFA_URL.trimEnd('/') + "/reset")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching {
                    val obj = json.parseToJsonElement(payload).jsonObject
                    obj["error"]?.toString()?.trim('"') ?: obj["message"]?.toString()?.trim('"')
                }.getOrNull()
                error(message ?: when (response.code) {
                    400 -> "The PIN or password was rejected. Check the details and password requirements."
                    401 -> "That reset PIN has expired. Request a new one."
                    else -> "Password reset failed (HTTP ${response.code})."
                })
            }
            // jfa-go's /reset endpoint returns a boolResponse JSON object:
            // {"success":true} on success, or {"error":true} when the reset fails.
            // Never treat an empty, HTML, or unrecognized 2xx response as success:
            // Cloudflare/proxy error pages can otherwise make the UI report a false reset.
            val result = runCatching {
                val root = json.parseToJsonElement(payload)
                val obj = root as? kotlinx.serialization.json.JsonObject
                    ?: error("Unexpected password-reset response.")
                val successValue = obj["success"]?.toString()?.toBooleanStrictOrNull()
                val errorValue = obj["error"]?.toString()?.toBooleanStrictOrNull()
                when {
                    successValue == true && errorValue != true -> true
                    successValue == false || errorValue == true -> false
                    else -> error("The account portal did not confirm the password change.")
                }
            }.getOrElse { cause ->
                if (cause.message?.contains("did not confirm") == true ||
                    cause.message?.contains("Unexpected password-reset") == true) {
                    throw cause
                }
                error("The account portal returned an unreadable password-reset response. The password was not confirmed as changed.")
            }
            if (!result) error("The reset PIN was rejected or the password could not be changed. Request a new reset link and try again.")
        }
    }

    suspend fun changePassword(currentPw: String, newPw: String) {
        val body = buildJsonObject { put("CurrentPw", currentPw); put("NewPw", newPw) }.toString()
        call("POST", "/Users/$userId/Password", body)
    }

    // ---- show requests ----
    fun requestText(title: String, year: String, category: String): String =
        "New request from ${username.ifEmpty { "a user" }}: $title" +
            (if (year.isNotEmpty()) " ($year)" else "") + " - $category"

    /** Returns true if delivered to REQUEST_WEBHOOK, false if no webhook is configured. */
    suspend fun sendRequest(title: String, year: String, category: String): Boolean {
        if (REQUEST_WEBHOOK.isEmpty()) return false
        val body = buildJsonObject {
            put("content", requestText(title, year, category))
            put("title", title); put("year", year); put("category", category); put("requestedBy", username)
        }.toString()
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(REQUEST_WEBHOOK)
                .post(body.toRequestBody("application/json".toMediaType())).build()
            http.newCall(req).execute().use { r -> if (!r.isSuccessful) error("HTTP ${r.code}") }
        }
        return true
    }

    suspend fun views(): List<Item> =
        json.decodeFromString<ItemsResult>(call("GET", "/Users/$userId/Views")).items

    /**
     * Loads media only from the named Jellyfin libraries. Jellyfin's Views endpoint
     * supplies the actual folder IDs, so the app never guesses by genre or media type.
     * Library labels are normalized so names such as "Jellyfin Anime Library" and
     * "Anime" resolve to the same exact library name without substring matching.
     */
    private fun normalizedLibraryName(value: String): String =
        value.lowercase()
            .replace("jellyfin", "")
            .replace("library", "")
            .replace(Regex("[^a-z0-9]"), "")

    suspend fun libraryItems(libraryNames: List<String>, itemTypes: List<String>): List<Item> {
        val wanted = libraryNames.map(::normalizedLibraryName).toSet()
        val libraries = views().filter { normalizedLibraryName(it.name) in wanted }
        if (libraries.isEmpty()) return emptyList()
        return coroutineScope {
            libraries.flatMap { library ->
                itemTypes.map { itemType ->
                    async { byType(itemType, parentId = library.id) }
                }
            }.flatMap { it.await() }.distinctBy { it.id }
        }
    }

    suspend fun resume(): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Users/$userId/Items/Resume?limit=12&mediaTypes=Video&fields=Overview,ImageTags,BackdropImageTags,ParentBackdropItemId,RunTimeTicks,UserData,SeriesName,IndexNumber,ParentIndexNumber,ProductionYear")).items

    /** Random movies/series that have backdrops, for the home carousel. */
    suspend fun featured(): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Items?userId=$userId&recursive=true&includeItemTypes=Movie,Series&imageTypes=Backdrop&sortBy=Random&limit=7&fields=Overview,Genres,ImageTags,BackdropImageTags,ParentBackdropItemId")
    ).items

    suspend fun trending(): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Items?userId=$userId&recursive=true&includeItemTypes=Movie,Series&sortBy=DateCreated&sortOrder=Descending&limit=20&fields=Overview,Genres,ImageTags,BackdropImageTags,ParentBackdropItemId")
    ).items

    /**
     * Loads the newest titles from the exact Jellyfin libraries selected by Allervue.
     * Each library is queried independently so Anime never leaks into Movies or Series.
     */
    suspend fun latestFromLibraries(libraryNames: List<String>, itemTypes: List<String>, limit: Int = 18): List<Item> {
        val wanted = libraryNames.map(::normalizedLibraryName).toSet()
        val libraries = views().filter { normalizedLibraryName(it.name) in wanted }
        if (libraries.isEmpty()) return emptyList()
        return coroutineScope {
            libraries.map { library ->
                async {
                    json.decodeFromString<ItemsResult>(
                        call("GET", "/Items?userId=$userId&parentId=${library.id}&recursive=true&includeItemTypes=${itemTypes.joinToString(",")}&sortBy=DateCreated&sortOrder=Descending&limit=$limit&fields=Overview,Genres,ImageTags,BackdropImageTags,ParentBackdropItemId,ProductionYear,DateCreated,RunTimeTicks,UserData,SeriesName,IndexNumber,ParentIndexNumber")
                    ).items
                }
            }.flatMap { it.await() }
                .distinctBy { it.id }
                .sortedByDescending { it.dateCreated.orEmpty() }
                .take(limit)
        }
    }

    suspend fun suggestions(): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Items?userId=$userId&recursive=true&includeItemTypes=Movie,Series&sortBy=Random&limit=12")
    ).items

    /**
     * Personal taste ranking built from this Jellyfin user's actual watch history and favorites.
     * All ranking runs locally in the app; no viewing history is sent to a third-party AI service.
     */
    suspend fun personalizedPicks(excludeIds: Set<String> = emptySet()): List<Item> {
        val fields = "Overview,Genres,Tags,People,Studios,ProductionLocations,CommunityRating,UserData,ImageTags,BackdropImageTags,ParentBackdropItemId"
        return coroutineScope {
            val historyTask = async {
                runCatching {
                    json.decodeFromString<ItemsResult>(call(
                        "GET", "/Users/$userId/Items?recursive=true&isPlayed=true&includeItemTypes=Movie,Series&sortBy=DatePlayed&sortOrder=Descending&limit=80&fields=$fields"
                    )).items
                }.getOrDefault(emptyList())
            }
            val favoritesTask = async {
                runCatching {
                    json.decodeFromString<ItemsResult>(call(
                        "GET", "/Items?userId=$userId&recursive=true&isFavorite=true&includeItemTypes=Movie,Series&limit=100&fields=$fields"
                    )).items
                }.getOrDefault(emptyList())
            }
            val candidatesTask = async {
                json.decodeFromString<ItemsResult>(call(
                    "GET", "/Items?userId=$userId&recursive=true&includeItemTypes=Movie,Series&sortBy=Random&limit=300&fields=$fields"
                )).items
            }
            val candidates = candidatesTask.await()
            val history = historyTask.await()
            val favorites = favoritesTask.await()
            val ranked = RecommendationEngine.rank(candidates, history, favorites, excludeIds)
            recommendationReasons = ranked.associate { it.id to RecommendationEngine.explanation(it, history, favorites) }
            recommendationReasonsUserId = userId
            ranked
        }
    }

    suspend fun byType(
        type: String, genre: String? = null, year: Int? = null,
        minRating: Double? = null, resolution: String? = null, watched: String? = null,
        parentId: String? = null
    ): List<Item> {
        val params = mutableListOf(
            "userId=$userId", "recursive=true", "includeItemTypes=$type",
            "sortBy=SortName", "limit=500",
            "fields=Genres,Tags,Overview,ProductionLocations,CommunityRating,UserData"
        )
        parentId?.takeIf { it.isNotBlank() }?.let { params += "ParentId=${URLEncoder.encode(it, "UTF-8")}" }
        genre?.takeIf { it.isNotBlank() }?.let { params += "genres=${URLEncoder.encode(it, "UTF-8")}" }
        year?.let { params += "years=$it" }
        minRating?.let { params += "minCommunityRating=$it" }
        when (resolution) {
            "HD" -> params += "isHd=true"
            "4K" -> params += "is4K=true"
        }
        when (watched) {
            "Watched" -> params += "isPlayed=true"
            "Unwatched" -> params += "isPlayed=false"
        }
        return json.decodeFromString<ItemsResult>(
            call("GET", "/Items?${params.joinToString("&")}")
        ).items
    }

    /** Chapter start positions supplied by Jellyfin item metadata. */
    suspend fun chapterPositions(id: String): List<Long> = runCatching {
        val root = json.parseToJsonElement(call("GET", "/Users/$userId/Items/$id?Fields=Chapters"))
        val chapters = (root as? kotlinx.serialization.json.JsonObject)?.get("Chapters")
            as? kotlinx.serialization.json.JsonArray ?: return@runCatching emptyList()
        chapters.mapNotNull { element ->
            val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            val ticks = obj["StartPositionTicks"]?.toString()?.toLongOrNull()
                ?: return@mapNotNull null
            (ticks / 10_000L).takeIf { it > 0L }
        }.distinct().sorted()
    }.getOrDefault(emptyList())

    /**
     * Reads Jellyfin's native Media Segments API (used by Intro Skipper on Jellyfin 12).
     * Segment timestamps are 100-nanosecond ticks (10,000 ticks per millisecond).
     *
     * Some server/plugin combinations ignore the type filter or return an empty filtered
     * projection. Retry the unfiltered endpoint in that case and filter locally. This is
     * best-effort metadata and must never sit on the playback startup path.
     */
    suspend fun introSegments(id: String): List<Pair<Long, Long>> = withContext(Dispatchers.IO) {
        fun parseSegments(payload: String): List<Pair<Long, Long>> {
            val root = json.parseToJsonElement(payload)
            val array = when (root) {
                is kotlinx.serialization.json.JsonArray -> root
                is kotlinx.serialization.json.JsonObject -> {
                    val candidate = root["Items"] ?: root["items"]
                        ?: root["MediaSegments"] ?: root["mediaSegments"]
                        ?: root["Segments"] ?: root["segments"]
                    candidate as? kotlinx.serialization.json.JsonArray
                        ?: kotlinx.serialization.json.JsonArray(emptyList())
                }
                else -> kotlinx.serialization.json.JsonArray(emptyList())
            }
            return array.mapNotNull { element ->
                val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val type = (obj["Type"] ?: obj["type"])?.toString()?.trim('"').orEmpty()
                if (!type.equals("Intro", ignoreCase = true)) return@mapNotNull null
                val start = (obj["StartTicks"] ?: obj["startTicks"])
                    ?.let { runCatching { it.toString().trim('"').toLong() }.getOrNull() }
                    ?: return@mapNotNull null
                val end = (obj["EndTicks"] ?: obj["endTicks"])
                    ?.let { runCatching { it.toString().trim('"').toLong() }.getOrNull() }
                    ?: return@mapNotNull null
                if (start < 0L || end <= start) null else (start / 10_000L) to (end / 10_000L)
            }.distinct().sortedBy { it.first }
        }

        val filtered = runCatching {
            parseSegments(call("GET", "/MediaSegments/$id?includeSegmentTypes=Intro"))
        }.getOrDefault(emptyList())
        if (filtered.isNotEmpty()) return@withContext filtered

        // Fallback for servers that do not honor includeSegmentTypes consistently.
        runCatching {
            parseSegments(call("GET", "/MediaSegments/$id"))
        }.getOrDefault(emptyList())
    }

    suspend fun favorites(): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Items?userId=$userId&recursive=true&isFavorite=true&includeItemTypes=Movie,Series,Episode&sortBy=SortName&fields=Genres,Tags,ParentId,SeriesId,ImageTags,BackdropImageTags,ParentBackdropItemId")
    ).items

    suspend fun setFavorite(id: String, favorite: Boolean) {
        call(if (favorite) "POST" else "DELETE", "/Users/$userId/FavoriteItems/$id")
    }

    /** Marks a title as watched in the signed-in Jellyfin user's account. */
    suspend fun markPlayed(id: String) {
        call("POST", "/Users/$userId/PlayedItems/$id")
    }

    suspend fun similar(id: String): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Items/$id/Similar?userId=$userId&limit=12")
    ).items

    suspend fun search(q: String): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Items?userId=$userId&searchTerm=${URLEncoder.encode(q, "UTF-8")}&recursive=true&includeItemTypes=Movie,Series,Episode&limit=40")
    ).items

    suspend fun latest(parentId: String): List<Item> = json.decodeFromString<List<Item>>(
        call("GET", "/Users/$userId/Items/Latest?parentId=$parentId&limit=16&fields=Overview,Genres"))

    suspend fun children(parentId: String): List<Item> = json.decodeFromString<ItemsResult>(
        call("GET", "/Items?userId=$userId&parentId=$parentId&sortBy=ParentIndexNumber,IndexNumber,SortName&fields=Overview")
    ).items

    suspend fun item(id: String): Item =
        json.decodeFromString(call("GET", "/Users/$userId/Items/$id"))

    /** Episode to play for a Series (next up, else first) or a Season (first). */
    suspend fun nextEpisode(id: String, type: String): Item? {
        if (type == "Series") {
            val up = runCatching {
                json.decodeFromString<ItemsResult>(call("GET", "/Shows/NextUp?userId=$userId&seriesId=$id&limit=1")).items
            }.getOrNull()
            if (!up.isNullOrEmpty()) return up.first()
        }
        return json.decodeFromString<ItemsResult>(call("GET",
            "/Items?userId=$userId&parentId=$id&recursive=true&includeItemTypes=Episode&sortBy=ParentIndexNumber,IndexNumber&limit=1")
        ).items.firstOrNull()
    }

    // ---- images ----
    // Coil does not inherit the authenticated OkHttp headers used by Api.call().
    // Jellyfin image requests therefore need the API token in the URL.
    private fun authenticatedImage(path: String): String =
        base + path + (if (token.isNotBlank()) (if (path.contains("?")) "&" else "?") + "api_key=$token" else "")

    /** Lightweight artwork for small Home orbit nodes; avoid downloading full posters. */
    fun orbitPoster(i: Item): String {
        val imageId = if (i.type == "Episode" && i.seriesId != null) i.seriesId else i.id
        val imageType = when {
            i.imageTags?.containsKey("Primary") == true -> "Primary"
            i.imageTags?.containsKey("Thumb") == true -> "Thumb"
            !i.backdropTags.isNullOrEmpty() -> "Backdrop/0"
            !i.parentBackdropItemId.isNullOrBlank() -> return authenticatedImage(
                "/Items/${i.parentBackdropItemId}/Images/Backdrop/0?maxWidth=192&quality=65"
            )
            else -> "Primary"
        }
        return authenticatedImage("/Items/$imageId/Images/$imageType?maxWidth=192&quality=65")
    }

    fun poster(i: Item): String {
        // Episodes often have no poster of their own; use series artwork in that case.
        val hasOwnArtwork = i.imageTags?.containsKey("Primary") == true ||
            i.imageTags?.containsKey("Thumb") == true || !i.backdropTags.isNullOrEmpty()
        val imageId = if (i.type == "Episode" && !hasOwnArtwork && !i.seriesId.isNullOrBlank()) i.seriesId else i.id
        val imageType = when {
            i.imageTags?.containsKey("Primary") == true -> "Primary"
            i.imageTags?.containsKey("Thumb") == true -> "Thumb"
            !i.backdropTags.isNullOrEmpty() -> "Backdrop/0"
            !i.parentBackdropItemId.isNullOrBlank() -> return authenticatedImage("/Items/${i.parentBackdropItemId}/Images/Backdrop/0?maxHeight=500&quality=90")
            else -> "Primary"
        }
        return authenticatedImage("/Items/$imageId/Images/$imageType?maxHeight=500&quality=90")
    }

    fun heroImage(i: Item): String =
        authenticatedImage("/Items/${if (i.type == "Episode" && i.seriesId != null) i.seriesId else i.id}/Images/Primary?maxHeight=640&quality=75")

    /** Center artwork is displayed in a ~200dp circle; cap requests to reduce swap latency. */
    fun homeCenterImage(i: Item): String = when {
        !i.backdropTags.isNullOrEmpty() -> authenticatedImage("/Items/${i.id}/Images/Backdrop/0?maxWidth=480&quality=70")
        !i.parentBackdropItemId.isNullOrEmpty() -> authenticatedImage("/Items/${i.parentBackdropItemId}/Images/Backdrop/0?maxWidth=480&quality=70")
        i.imageTags?.containsKey("Thumb") == true -> authenticatedImage("/Items/${i.id}/Images/Thumb?maxWidth=480&quality=70")
        else -> authenticatedImage("/Items/${i.id}/Images/Primary?maxWidth=480&quality=70")
    }

    fun landscape(i: Item): String = when {
        !i.backdropTags.isNullOrEmpty() -> authenticatedImage("/Items/${i.id}/Images/Backdrop/0?maxWidth=600&quality=85")
        i.imageTags?.containsKey("Thumb") == true -> authenticatedImage("/Items/${i.id}/Images/Thumb?maxWidth=600")
        i.imageTags?.containsKey("Primary") == true -> authenticatedImage("/Items/${i.id}/Images/Primary?maxWidth=600")
        !i.parentBackdropItemId.isNullOrEmpty() -> authenticatedImage("/Items/${i.parentBackdropItemId}/Images/Backdrop/0?maxWidth=600")
        else -> authenticatedImage("/Items/${i.id}/Images/Primary?maxWidth=600")
    }

    /** Tiny image; upscaled + blurred in the UI for the home-page background. */
    fun blurBg(i: Item): String = when {
        !i.backdropTags.isNullOrEmpty() -> authenticatedImage("/Items/${i.id}/Images/Backdrop/0?maxWidth=96&quality=40")
        !i.parentBackdropItemId.isNullOrEmpty() -> authenticatedImage("/Items/${i.parentBackdropItemId}/Images/Backdrop/0?maxWidth=96&quality=40")
        else -> authenticatedImage("/Items/${i.id}/Images/Primary?maxWidth=96&quality=40")
    }

    fun backdrop(i: Item): String = when {
        !i.backdropTags.isNullOrEmpty() -> authenticatedImage("/Items/${i.id}/Images/Backdrop/0?maxWidth=1280&quality=85")
        !i.parentBackdropItemId.isNullOrEmpty() -> authenticatedImage("/Items/${i.parentBackdropItemId}/Images/Backdrop/0?maxWidth=1280&quality=85")
        i.imageTags?.containsKey("Thumb") == true -> authenticatedImage("/Items/${i.id}/Images/Thumb?maxWidth=1280&quality=85")
        else -> authenticatedImage("/Items/${i.id}/Images/Primary?maxWidth=1280")
    }

    // ---- playback ----
    fun streamUrl(id: String, sourceId: String? = null): String {
        val sourceParam = sourceId?.takeIf { it.isNotBlank() }?.let { "&MediaSourceId=$it" }.orEmpty()
        return "$base/Videos/$id/stream?static=true$sourceParam&api_key=$token"
    }

    /** HLS transcode URL honoring the chosen quality (max height/bitrate) and audio channel layout. */
    fun hlsUrl(id: String, sourceId: String, q: Quality, a: AudioMode, sessionId: String): String {
        val sb = StringBuilder("$base/Videos/$id/master.m3u8")
        sb.append("?MediaSourceId=$sourceId&DeviceId=allerix-android&PlaySessionId=$sessionId&api_key=$token")
        sb.append("&SegmentContainer=ts&MinSegments=2&BreakOnNonKeyFrames=true&AudioCodec=aac")
        if (q == Quality.ORIGINAL) sb.append("&VideoCodec=h264,hevc&AllowVideoStreamCopy=true")
        else sb.append("&VideoCodec=h264&AllowVideoStreamCopy=false&MaxHeight=${q.height}&VideoBitrate=${q.videoBitrate}")
        if (a == AudioMode.ORIGINAL) sb.append("&AllowAudioStreamCopy=true")
        else sb.append("&AllowAudioStreamCopy=false&MaxAudioChannels=${a.channels}" +
            "&TranscodingMaxAudioChannels=${a.channels}&AudioBitrate=${a.bitrate}")
        return sb.toString()
    }

    private fun withParams(url: String, overrides: List<Pair<String, String>>): String {
        val parts = url.split("?", limit = 2)
        val query = if (parts.size > 1) parts[1] else ""
        val keys = overrides.map { it.first.lowercase() }.toSet()
        val kept = query.split("&").filter { it.isNotEmpty() && it.substringBefore("=").lowercase() !in keys }
        return parts[0] + "?" + (kept + overrides.map { "${it.first}=${it.second}" }).joinToString("&")
    }

    /**
     * Asks the server (PlaybackInfo) for a valid transcoding URL for the chosen quality/audio,
     * the same way official Jellyfin clients do. Falls back to a hand-built HLS URL if that fails.
     */
    suspend fun transcodeUrl(id: String, sourceId: String, q: Quality, a: AudioMode, fallbackSession: String): TranscodeInfo {
        val ch = if (a == AudioMode.ORIGINAL) 6 else a.channels
        val audioBr = if (a == AudioMode.ORIGINAL) 384_000 else a.bitrate
        val maxBitrate = if (q == Quality.ORIGINAL) 120_000_000 else q.videoBitrate + audioBr
        try {
            val profile = buildJsonObject {
                put("Name", "Allerix Android")
                put("MaxStreamingBitrate", maxBitrate)
                put("MaxStaticBitrate", 200_000_000)
                put("MusicStreamingTranscodingBitrate", 192_000)
                putJsonArray("DirectPlayProfiles") { }
                putJsonArray("TranscodingProfiles") {
                    addJsonObject {
                        put("Container", "ts"); put("Type", "Video"); put("Protocol", "hls"); put("Context", "Streaming")
                        put("VideoCodec", if (q == Quality.ORIGINAL) "h264,hevc" else "h264")
                        put("AudioCodec", "aac"); put("MaxAudioChannels", ch.toString())
                        put("MinSegments", "2"); put("BreakOnNonKeyFrames", true)
                    }
                }
                putJsonArray("CodecProfiles") {
                    if (q.height > 0) addJsonObject {
                        put("Type", "Video")
                        putJsonArray("Conditions") {
                            addJsonObject {
                                put("Condition", "LessThanEqual"); put("Property", "Height")
                                put("Value", q.height.toString()); put("IsRequired", false)
                            }
                        }
                    }
                }
                putJsonArray("SubtitleProfiles") { addJsonObject { put("Format", "srt"); put("Method", "External") } }
            }
            val body = buildJsonObject {
                put("UserId", userId); put("MediaSourceId", sourceId)
                put("MaxStreamingBitrate", maxBitrate); put("MaxAudioChannels", ch)
                put("EnableDirectPlay", false); put("EnableDirectStream", false); put("EnableTranscoding", true)
                put("AllowVideoStreamCopy", q == Quality.ORIGINAL); put("AllowAudioStreamCopy", a == AudioMode.ORIGINAL)
                put("AutoOpenLiveStream", false)
                put("DeviceProfile", profile)
            }.toString()
            val info = json.decodeFromString<PlaybackInfo>(call("POST", "/Items/$id/PlaybackInfo", body))
            val src = info.sources.firstOrNull { it.id == sourceId } ?: info.sources.firstOrNull()
            val tu = src?.transcodingUrl
            if (!tu.isNullOrEmpty()) {
                var url = if (tu.startsWith("http")) tu else base + (if (tu.startsWith("/")) tu else "/$tu")
                val overrides = ArrayList<Pair<String, String>>()
                if (q != Quality.ORIGINAL) {
                    overrides += "MaxHeight" to q.height.toString()
                    overrides += "VideoBitrate" to q.videoBitrate.toString()
                }
                if (a != AudioMode.ORIGINAL) {
                    overrides += "MaxAudioChannels" to a.channels.toString()
                    overrides += "TranscodingMaxAudioChannels" to a.channels.toString()
                    overrides += "AudioBitrate" to a.bitrate.toString()
                }
                if (!url.contains("api_key=")) overrides += "api_key" to token
                url = withParams(url, overrides)
                return TranscodeInfo(url, info.playSessionId ?: fallbackSession)
            }
        } catch (e: Exception) { /* fall through to the manual URL */ }
        return TranscodeInfo(hlsUrl(id, sourceId, q, a, fallbackSession), fallbackSession)
    }

    /**
     * "Auto": send the server a profile built from this phone's real decoders, then follow its decision:
     * direct play when the phone can handle the file, otherwise a transcode that fixes only what is unsupported.
     */
    suspend fun autoPlan(ctx: Context, id: String, sourceId: String, fallbackSession: String): PlaybackPlan {
        val direct = PlaybackPlan(streamUrl(id, sourceId), false, false, fallbackSession, "Direct play")
        try {
            val caps = withContext(Dispatchers.IO) { Device.caps(ctx) }   // first scan of decoders can take a moment
            val saveData = ctx.getSharedPreferences("player", Context.MODE_PRIVATE).getBoolean("save_data", true)
            val pol = Device.policy(ctx, caps, saveData)
            val vcaps = Device.directPlayVideo(caps)
            val vNames = vcaps.map { it.first }
            val aNames = caps.audioCodecs
            val profile = buildJsonObject {
                put("Name", "Allerix Android")
                put("MaxStreamingBitrate", pol.maxBitrate)
                put("MaxStaticBitrate", pol.maxBitrate)
                put("MusicStreamingTranscodingBitrate", 192_000)
                putJsonArray("DirectPlayProfiles") {
                    addJsonObject {
                        put("Type", "Video")
                        put("Container", "mp4,m4v,mkv,webm,mov,ts,mpegts,3gp,flv,mpg,mpeg")
                        put("VideoCodec", vNames.joinToString(","))
                        put("AudioCodec", aNames.joinToString(","))
                    }
                }
                putJsonArray("TranscodingProfiles") {
                    addJsonObject {
                        put("Container", "ts"); put("Type", "Video"); put("Protocol", "hls"); put("Context", "Streaming")
                        put("VideoCodec", if (vNames.contains("hevc")) "h264,hevc" else "h264")
                        put("AudioCodec", "aac"); put("MaxAudioChannels", "6")
                        put("MinSegments", "2"); put("BreakOnNonKeyFrames", true)
                    }
                }
                putJsonArray("CodecProfiles") {
                    addJsonObject {
                        put("Type", "Video")
                        putJsonArray("Conditions") {
                            addJsonObject {
                                put("Condition", "LessThanEqual"); put("Property", "Height")
                                put("Value", pol.maxHeight.toString()); put("IsRequired", false)
                            }
                        }
                    }
                    for ((name, h) in vcaps) {
                        addJsonObject {
                            put("Type", "Video"); put("Codec", name)
                            putJsonArray("Conditions") {
                                addJsonObject {
                                    put("Condition", "LessThanEqual"); put("Property", "Height")
                                    put("Value", h.toString()); put("IsRequired", false)
                                }
                            }
                        }
                    }
                }
                putJsonArray("SubtitleProfiles") {
                    for (f in listOf("srt", "ass", "ssa", "vtt")) {
                        addJsonObject { put("Format", f); put("Method", "External") }
                    }
                }
            }
            val body = buildJsonObject {
                put("UserId", userId); put("MediaSourceId", sourceId)
                put("MaxStreamingBitrate", pol.maxBitrate)
                put("EnableDirectPlay", true); put("EnableDirectStream", true); put("EnableTranscoding", true)
                put("AllowVideoStreamCopy", true); put("AllowAudioStreamCopy", true)
                put("AutoOpenLiveStream", false)
                put("DeviceProfile", profile)
            }.toString()
            val info = json.decodeFromString<PlaybackInfo>(call("POST", "/Items/$id/PlaybackInfo", body))
            val src = info.sources.firstOrNull { it.id == sourceId } ?: info.sources.firstOrNull() ?: return direct
            val sid = info.playSessionId ?: fallbackSession
            val tu = src.transcodingUrl
            if (src.directPlay && tu.isNullOrEmpty()) return PlaybackPlan(streamUrl(id, sourceId), false, false, sid, "Direct play")
            if (!tu.isNullOrEmpty()) {
                // AUTO must not silently start a server transcode before the local
                // recovery chain has had a chance. Start with the original stream;
                // PlayerActivity escalates through libmpv, local copy and on-device
                // 1080p conversion only if the phone cannot play it.
                return PlaybackPlan(
                    streamUrl(id, sourceId), false, false, sid,
                    "Direct play · local recovery enabled"
                )
            }
        } catch (e: Exception) { /* fall back to direct play below */ }
        return direct
    }

    fun subtitleUrl(id: String, sourceId: String, index: Int, ext: String = "srt") =
        "$base/Videos/$id/$sourceId/Subtitles/$index/Stream.$ext?api_key=$token"

    suspend fun fetchBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("X-Emby-Token", token)
            .header("X-MediaBrowser-Token", token)
            .build()
        http.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.bytes() ?: ByteArray(0)
        }
    }

    /** UTF-8 first; falls back to Windows-1252 for old Latin subtitle files. */
    fun decodeText(b: ByteArray): String {
        val s = String(b, Charsets.UTF_8)
        return if (s.count { it == '\uFFFD' } > 3) String(b, java.nio.charset.Charset.forName("windows-1252")) else s
    }

    /** kind: "start" | "progress" | "stop" */
    suspend fun report(kind: String, itemId: String, sourceId: String, posMs: Long, paused: Boolean,
                       transcoding: Boolean = false, sessionId: String = "") {
        val path = when (kind) {
            "start" -> "/Sessions/Playing"
            "progress" -> "/Sessions/Playing/Progress"
            else -> "/Sessions/Playing/Stopped"
        }
        val body = buildJsonObject {
            put("ItemId", itemId); put("MediaSourceId", sourceId)
            put("PositionTicks", posMs * 10_000); put("IsPaused", paused)
            put("PlayMethod", if (transcoding) "Transcode" else "DirectPlay")
            if (sessionId.isNotEmpty()) put("PlaySessionId", sessionId)
        }.toString()
        runCatching { call("POST", path, body) }
    }
}
