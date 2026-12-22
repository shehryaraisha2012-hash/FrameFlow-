package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val TAG = "FrameFlowLocalRepo"
const val LOCAL_CREATOR_ID = "local_creator"

class FrameFlowRepository(context: Context) {

    private val storageDir = File(context.applicationContext.filesDir, "frameflow")
    private val profileFile = File(storageDir, "profile.json")
    private val projectsFile = File(storageDir, "projects.json")
    private val assetsFile = File(storageDir, "assets.json")
    private val notificationsFile = File(storageDir, "notifications.json")
    private val showcasesFile = File(storageDir, "showcases.json")
    private val versionsFile = File(storageDir, "versions.json")

    private val ioMutex = Mutex()
    private var loaded = false

    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val projectsFlow = MutableStateFlow<List<AnimationProject>>(emptyList())
    private val assetsFlow = MutableStateFlow<List<UserAssetRecord>>(emptyList())
    private val notificationsFlow = MutableStateFlow<List<UserNotification>>(emptyList())
    private val showcasesFlow = MutableStateFlow<List<PublicShowcase>>(emptyList())
    private val versionsFlow = MutableStateFlow<List<ProjectVersionRecord>>(emptyList())

    private suspend fun ensureLoaded() {
        if (loaded) return
        ioMutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                if (!storageDir.exists()) storageDir.mkdirs()
                profileFlow.value = readProfile()
                projectsFlow.value = readProjects()
                assetsFlow.value = readAssets()
                notificationsFlow.value = readNotifications()
                showcasesFlow.value = readShowcases()
                versionsFlow.value = readVersions()
            }
            loaded = true
        }
    }

    // --- USER PROFILE ---

    fun observeProfile(userId: String): Flow<UserProfile?> = profileFlow

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        photoUrl: String?
    ): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            if (profileFlow.value == null) {
                val now = System.currentTimeMillis()
                val safeName = displayName.trim().ifBlank { "Animator" }.take(80)
                val baseHandle = safeName.lowercase()
                    .replace(Regex("[^a-z0-9_]"), "")
                    .ifBlank { "creator" }
                    .take(24)
                val profile = UserProfile(
                    id = userId,
                    userId = userId,
                    username = baseHandle,
                    displayName = safeName,
                    bio = "2D animator creating with FrameFlow Studio.",
                    photoUrl = photoUrl?.take(500) ?: "",
                    preferredFps = 12L,
                    defaultCanvasPreset = CanvasPreset.CLASSIC_4_3.name,
                    onionSkinOpacity = 0.32,
                    darkTheme = true,
                    autoSave = true,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                profileFlow.value = profile
                writeProfile(profile)

                val welcome = UserNotification(
                    id = UUID.randomUUID().toString(),
                    userId = userId,
                    title = "Welcome to FrameFlow",
                    message = "Draw a figure in Studio and ask the AI Animation Assistant to bring it to life.",
                    kind = "WELCOME",
                    read = false,
                    createdAtMillis = now
                )
                val nextNotifs = listOf(welcome) + notificationsFlow.value
                notificationsFlow.value = nextNotifs
                writeNotifications(nextNotifs)
            }
        }
    }

    suspend fun updateProfile(
        userId: String,
        username: String,
        displayName: String,
        bio: String
    ): Result<Unit> = runLocalOp {
        ensureLoaded()
        val cleanUser = username.trim().take(40)
        require(cleanUser.length >= 2) { "Username must be at least 2 characters." }
        val cleanDisplay = displayName.trim().take(80)
        require(cleanDisplay.isNotEmpty()) { "Display name cannot be empty." }
        ioMutex.withLock {
            val current = profileFlow.value ?: UserProfile(id = userId, userId = userId)
            val updated = current.copy(
                userId = userId,
                username = cleanUser,
                displayName = cleanDisplay,
                bio = bio.trim().take(300),
                updatedAtMillis = System.currentTimeMillis()
            )
            profileFlow.value = updated
            writeProfile(updated)
        }
    }

    suspend fun updatePreferences(
        userId: String,
        preferredFps: Int,
        defaultCanvasPreset: String,
        onionSkinOpacity: Float,
        darkTheme: Boolean,
        autoSave: Boolean
    ): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            val current = profileFlow.value ?: UserProfile(id = userId, userId = userId)
            val updated = current.copy(
                userId = userId,
                preferredFps = preferredFps.coerceIn(1, 60).toLong(),
                defaultCanvasPreset = defaultCanvasPreset.take(40),
                onionSkinOpacity = onionSkinOpacity.coerceIn(0f, 1f).toDouble(),
                darkTheme = darkTheme,
                autoSave = autoSave,
                updatedAtMillis = System.currentTimeMillis()
            )
            profileFlow.value = updated
            writeProfile(updated)
        }
    }

    // --- PROJECTS ---

    fun observeProjects(userId: String): Flow<List<AnimationProject>> =
        projectsFlow.map { list -> list.sortedByDescending { it.updatedAtMillis } }

    suspend fun createProject(
        userId: String,
        title: String,
        description: String = "",
        category: String = "Character",
        scene: AnimationScene = AnimationScene(),
        accentHex: String = "#7C5CFC"
    ): Result<String> = runLocalOp {
        ensureLoaded()
        val cleanTitle = title.trim().ifBlank { "Untitled Animation" }.take(120)
        val encoded = SceneSerializer.encode(scene)
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val project = AnimationProject(
            id = id,
            userId = userId,
            title = cleanTitle,
            description = description.trim().take(500),
            category = category.take(50),
            canvasWidth = scene.canvasWidth.coerceIn(64, 4096).toLong(),
            canvasHeight = scene.canvasHeight.coerceIn(64, 4096).toLong(),
            fps = scene.fps.coerceIn(1, 60).toLong(),
            layerCount = scene.maxLayerCount.coerceIn(1, 50).toLong(),
            frameCount = scene.frames.size.coerceIn(1, 300).toLong(),
            favorite = false,
            thumbnailColorHex = accentHex.take(16),
            sceneJson = encoded,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        ioMutex.withLock {
            val next = listOf(project) + projectsFlow.value
            projectsFlow.value = next
            writeProjects(next)
            appendNotificationLocked(userId, "Project created", "Saved \"$cleanTitle\" on this device.", "PROJECT", now)
        }
        id
    }

    suspend fun saveProjectScene(
        userId: String,
        projectId: String,
        title: String,
        scene: AnimationScene
    ): Result<Unit> = runLocalOp {
        ensureLoaded()
        require(projectId.isNotBlank()) { "Project ID required." }
        val encoded = SceneSerializer.encode(scene)
        val now = System.currentTimeMillis()
        ioMutex.withLock {
            val existing = projectsFlow.value
            val found = existing.any { it.id == projectId }
            val next = if (found) {
                existing.map { p ->
                    if (p.id == projectId) {
                        p.copy(
                            title = title.trim().ifBlank { "Untitled Animation" }.take(120),
                            canvasWidth = scene.canvasWidth.coerceIn(64, 4096).toLong(),
                            canvasHeight = scene.canvasHeight.coerceIn(64, 4096).toLong(),
                            fps = scene.fps.coerceIn(1, 60).toLong(),
                            layerCount = scene.maxLayerCount.coerceIn(1, 50).toLong(),
                            frameCount = scene.frames.size.coerceIn(1, 300).toLong(),
                            sceneJson = encoded,
                            updatedAtMillis = now
                        )
                    } else p
                }
            } else {
                listOf(
                    AnimationProject(
                        id = projectId,
                        userId = userId,
                        title = title.trim().ifBlank { "Untitled Animation" }.take(120),
                        canvasWidth = scene.canvasWidth.coerceIn(64, 4096).toLong(),
                        canvasHeight = scene.canvasHeight.coerceIn(64, 4096).toLong(),
                        fps = scene.fps.coerceIn(1, 60).toLong(),
                        layerCount = scene.maxLayerCount.coerceIn(1, 50).toLong(),
                        frameCount = scene.frames.size.coerceIn(1, 300).toLong(),
                        sceneJson = encoded,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                ) + existing
            }
            projectsFlow.value = next
            writeProjects(next)
        }
    }

    suspend fun renameProject(userId: String, projectId: String, newTitle: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        val clean = newTitle.trim().take(120)
        require(clean.isNotEmpty()) { "Title cannot be empty." }
        val now = System.currentTimeMillis()
        ioMutex.withLock {
            val next = projectsFlow.value.map { p ->
                if (p.id == projectId) p.copy(title = clean, updatedAtMillis = now) else p
            }
            projectsFlow.value = next
            writeProjects(next)
        }
    }

    suspend fun toggleProjectFavorite(userId: String, projectId: String, favorite: Boolean): Result<Unit> = runLocalOp {
        ensureLoaded()
        val now = System.currentTimeMillis()
        ioMutex.withLock {
            val next = projectsFlow.value.map { p ->
                if (p.id == projectId) p.copy(favorite = favorite, updatedAtMillis = now) else p
            }
            projectsFlow.value = next
            writeProjects(next)
        }
    }

    suspend fun duplicateProject(userId: String, source: AnimationProject): Result<String> {
        val scene = SceneSerializer.decode(source.sceneJson)
        return createProject(
            userId = userId,
            title = "${source.title.take(110)} Copy",
            description = source.description,
            category = source.category,
            scene = scene,
            accentHex = source.thumbnailColorHex
        )
    }

    suspend fun deleteProject(userId: String, projectId: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            val next = projectsFlow.value.filterNot { it.id == projectId }
            projectsFlow.value = next
            writeProjects(next)
            val nextVersions = versionsFlow.value.filterNot { it.projectId == projectId }
            if (nextVersions.size != versionsFlow.value.size) {
                versionsFlow.value = nextVersions
                writeVersions(nextVersions)
            }
        }
    }

    // --- PROJECT VERSION HISTORY ---

    fun observeVersions(projectId: String): Flow<List<ProjectVersionRecord>> =
        versionsFlow.map { list ->
            list.filter { it.projectId == projectId }.sortedByDescending { it.timestampMillis }
        }

    fun observeAllVersions(): Flow<List<ProjectVersionRecord>> =
        versionsFlow.map { list -> list.sortedByDescending { it.timestampMillis } }

    suspend fun saveVersion(
        projectId: String,
        label: String,
        scene: AnimationScene
    ): Result<ProjectVersionRecord> = runLocalOp {
        ensureLoaded()
        val record = ProjectVersionRecord(
            id = UUID.randomUUID().toString().take(12),
            projectId = projectId,
            label = label.trim().ifBlank { "Snapshot" }.take(80),
            timestampMillis = System.currentTimeMillis(),
            frameCount = scene.frames.size.coerceAtLeast(1),
            sceneJson = SceneSerializer.encode(scene)
        )
        ioMutex.withLock {
            val others = versionsFlow.value.filterNot { it.projectId == projectId }
            val forProject = (listOf(record) + versionsFlow.value.filter { it.projectId == projectId })
                .sortedByDescending { it.timestampMillis }
                .take(15)
            val next = forProject + others
            versionsFlow.value = next
            writeVersions(next)
        }
        record
    }

    suspend fun deleteVersion(versionId: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            val next = versionsFlow.value.filterNot { it.id == versionId }
            versionsFlow.value = next
            writeVersions(next)
        }
    }

    // --- USER ASSETS ---

    fun observeAssets(userId: String): Flow<List<UserAssetRecord>> = assetsFlow

    suspend fun addAsset(
        userId: String,
        name: String,
        category: String,
        fileType: String,
        keywords: String,
        strokeJson: String? = null,
        imageBase64: String? = null
    ): Result<String> = runLocalOp {
        ensureLoaded()
        val cleanCat = if (category in AssetCategories.uploadCategories) category else AssetCategories.USER_UPLOADS
        val cleanType = if (fileType in listOf("VECTOR", "PNG", "JPEG")) fileType else "PNG"
        val cleanName = name.trim().ifBlank { "Untitled Asset" }.take(100)
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val record = UserAssetRecord(
            id = id,
            userId = userId,
            name = cleanName,
            category = cleanCat,
            fileType = cleanType,
            keywords = keywords.trim().take(300),
            strokeJson = strokeJson?.take(250_000) ?: "",
            imageBase64 = imageBase64 ?: "",
            favorite = false,
            lastUsedAtMillis = 0L,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        ioMutex.withLock {
            val next = listOf(record) + assetsFlow.value
            assetsFlow.value = next
            writeAssets(next)
            appendNotificationLocked(userId, "Asset added", "Added \"$cleanName\" to your library.", "ASSET", now)
        }
        id
    }

    suspend fun renameAsset(userId: String, assetId: String, newName: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        val clean = newName.trim().take(100)
        require(clean.isNotEmpty()) { "Asset name cannot be empty." }
        val now = System.currentTimeMillis()
        ioMutex.withLock {
            val next = assetsFlow.value.map { a ->
                if (a.id == assetId) a.copy(name = clean, updatedAtMillis = now) else a
            }
            assetsFlow.value = next
            writeAssets(next)
        }
    }

    suspend fun toggleAssetFavorite(userId: String, assetId: String, favorite: Boolean): Result<Unit> = runLocalOp {
        ensureLoaded()
        val now = System.currentTimeMillis()
        ioMutex.withLock {
            val next = assetsFlow.value.map { a ->
                if (a.id == assetId) a.copy(favorite = favorite, updatedAtMillis = now) else a
            }
            assetsFlow.value = next
            writeAssets(next)
        }
    }

    suspend fun markAssetUsed(userId: String, assetId: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        val now = System.currentTimeMillis()
        ioMutex.withLock {
            val next = assetsFlow.value.map { a ->
                if (a.id == assetId) a.copy(lastUsedAtMillis = now, updatedAtMillis = now) else a
            }
            assetsFlow.value = next
            writeAssets(next)
        }
    }

    suspend fun deleteAsset(userId: String, assetId: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            val next = assetsFlow.value.filterNot { it.id == assetId }
            assetsFlow.value = next
            writeAssets(next)
        }
    }

    // --- NOTIFICATIONS ---

    fun observeNotifications(userId: String): Flow<List<UserNotification>> =
        notificationsFlow.map { list -> list.sortedByDescending { it.createdAtMillis } }

    suspend fun addNotification(
        userId: String,
        title: String,
        message: String,
        kind: String = "INFO"
    ): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            appendNotificationLocked(userId, title, message, kind, System.currentTimeMillis())
        }
    }

    private suspend fun appendNotificationLocked(
        userId: String,
        title: String,
        message: String,
        kind: String,
        now: Long
    ) {
        val notif = UserNotification(
            id = UUID.randomUUID().toString(),
            userId = userId,
            title = title.take(120),
            message = message.take(500),
            kind = kind.take(40),
            read = false,
            createdAtMillis = now
        )
        val next = (listOf(notif) + notificationsFlow.value).take(100)
        notificationsFlow.value = next
        writeNotifications(next)
    }

    suspend fun markNotificationRead(userId: String, notifId: String, read: Boolean): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            val next = notificationsFlow.value.map { n ->
                if (n.id == notifId) n.copy(read = read) else n
            }
            notificationsFlow.value = next
            writeNotifications(next)
        }
    }

    suspend fun deleteNotification(userId: String, notifId: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            val next = notificationsFlow.value.filterNot { it.id == notifId }
            notificationsFlow.value = next
            writeNotifications(next)
        }
    }

    // --- SHOWCASES (Local gallery) ---

    fun observeShowcases(userId: String): Flow<List<PublicShowcase>> =
        showcasesFlow.map { list -> list.filter { it.published }.sortedByDescending { it.createdAtMillis } }

    suspend fun publishShowcase(
        userId: String,
        authorName: String,
        project: AnimationProject
    ): Result<String> = runLocalOp {
        ensureLoaded()
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val showcase = PublicShowcase(
            id = id,
            authorUid = userId,
            authorName = authorName.trim().ifBlank { "Creator" }.take(80),
            title = project.title.take(120),
            category = project.category.ifBlank { "Animation" }.take(50),
            fps = project.fps.coerceIn(1, 60),
            frameCount = project.frameCount.coerceIn(1, 300),
            likeCount = 0L,
            published = true,
            accentHex = project.thumbnailColorHex.take(16),
            sceneJson = project.sceneJson,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        ioMutex.withLock {
            val next = listOf(showcase) + showcasesFlow.value
            showcasesFlow.value = next
            writeShowcases(next)
            appendNotificationLocked(userId, "Added to Showcase", "\"${project.title}\" is now in Explore.", "COMMUNITY", now)
        }
        id
    }

    suspend fun toggleLikeShowcase(showcaseId: String, increment: Boolean): Result<Unit> = runLocalOp {
        ensureLoaded()
        val now = System.currentTimeMillis()
        ioMutex.withLock {
            val next = showcasesFlow.value.map { sc ->
                if (sc.id == showcaseId) {
                    val delta = if (increment) 1L else -1L
                    sc.copy(likeCount = (sc.likeCount + delta).coerceAtLeast(0L), updatedAtMillis = now)
                } else sc
            }
            showcasesFlow.value = next
            writeShowcases(next)
        }
    }

    suspend fun deleteShowcase(showcaseId: String): Result<Unit> = runLocalOp {
        ensureLoaded()
        ioMutex.withLock {
            val next = showcasesFlow.value.filterNot { it.id == showcaseId }
            showcasesFlow.value = next
            writeShowcases(next)
        }
    }

    // --- ATOMIC JSON FILE I/O ---

    private suspend fun <T> runLocalOp(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Local storage error", e)
            Result.failure(e)
        }
    }

    private suspend fun writeTextAtomic(file: File, content: String) = withContext(Dispatchers.IO) {
        if (!storageDir.exists()) storageDir.mkdirs()
        val tmp = File(storageDir, "${file.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun readJsonObject(file: File): JSONObject? {
        if (!file.exists()) return null
        return runCatching { JSONObject(file.readText(Charsets.UTF_8)) }
            .onFailure { Log.w(TAG, "Failed reading ${file.name}", it) }
            .getOrNull()
    }

    private fun readJsonArray(file: File): JSONArray? {
        if (!file.exists()) return null
        return runCatching { JSONArray(file.readText(Charsets.UTF_8)) }
            .onFailure { Log.w(TAG, "Failed reading ${file.name}", it) }
            .getOrNull()
    }

    private fun readProfile(): UserProfile? {
        val obj = readJsonObject(profileFile) ?: return null
        return UserProfile(
            id = obj.optString("id"),
            userId = obj.optString("userId"),
            username = obj.optString("username"),
            displayName = obj.optString("displayName"),
            bio = obj.optString("bio"),
            photoUrl = obj.optString("photoUrl"),
            preferredFps = obj.optLong("preferredFps", 12L),
            defaultCanvasPreset = obj.optString("defaultCanvasPreset", CanvasPreset.CLASSIC_4_3.name),
            onionSkinOpacity = obj.optDouble("onionSkinOpacity", 0.32),
            darkTheme = obj.optBoolean("darkTheme", true),
            autoSave = obj.optBoolean("autoSave", true),
            createdAtMillis = obj.optLong("createdAtMillis", 0L),
            updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
        )
    }

    private suspend fun writeProfile(p: UserProfile) {
        val obj = JSONObject()
            .put("id", p.id)
            .put("userId", p.userId)
            .put("username", p.username)
            .put("displayName", p.displayName)
            .put("bio", p.bio)
            .put("photoUrl", p.photoUrl)
            .put("preferredFps", p.preferredFps)
            .put("defaultCanvasPreset", p.defaultCanvasPreset)
            .put("onionSkinOpacity", p.onionSkinOpacity)
            .put("darkTheme", p.darkTheme)
            .put("autoSave", p.autoSave)
            .put("createdAtMillis", p.createdAtMillis)
            .put("updatedAtMillis", p.updatedAtMillis)
        writeTextAtomic(profileFile, obj.toString())
    }

    private fun readProjects(): List<AnimationProject> {
        val arr = readJsonArray(projectsFile) ?: return emptyList()
        return List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            AnimationProject(
                id = obj.optString("id"),
                userId = obj.optString("userId"),
                title = obj.optString("title", "Untitled Animation"),
                description = obj.optString("description"),
                category = obj.optString("category", "Character"),
                canvasWidth = obj.optLong("canvasWidth", 1024L),
                canvasHeight = obj.optLong("canvasHeight", 768L),
                fps = obj.optLong("fps", 12L),
                layerCount = obj.optLong("layerCount", 1L),
                frameCount = obj.optLong("frameCount", 1L),
                favorite = obj.optBoolean("favorite", false),
                thumbnailColorHex = obj.optString("thumbnailColorHex", "#7C5CFC"),
                sceneJson = obj.optString("sceneJson"),
                createdAtMillis = obj.optLong("createdAtMillis", 0L),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }
    }

    private suspend fun writeProjects(list: List<AnimationProject>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("userId", p.userId)
                    .put("title", p.title)
                    .put("description", p.description)
                    .put("category", p.category)
                    .put("canvasWidth", p.canvasWidth)
                    .put("canvasHeight", p.canvasHeight)
                    .put("fps", p.fps)
                    .put("layerCount", p.layerCount)
                    .put("frameCount", p.frameCount)
                    .put("favorite", p.favorite)
                    .put("thumbnailColorHex", p.thumbnailColorHex)
                    .put("sceneJson", p.sceneJson)
                    .put("createdAtMillis", p.createdAtMillis)
                    .put("updatedAtMillis", p.updatedAtMillis)
            )
        }
        writeTextAtomic(projectsFile, arr.toString())
    }

    private fun readAssets(): List<UserAssetRecord> {
        val arr = readJsonArray(assetsFile) ?: return emptyList()
        return List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            UserAssetRecord(
                id = obj.optString("id"),
                userId = obj.optString("userId"),
                name = obj.optString("name"),
                category = obj.optString("category", AssetCategories.USER_UPLOADS),
                fileType = obj.optString("fileType", "PNG"),
                keywords = obj.optString("keywords"),
                strokeJson = obj.optString("strokeJson"),
                imageBase64 = obj.optString("imageBase64"),
                favorite = obj.optBoolean("favorite", false),
                lastUsedAtMillis = obj.optLong("lastUsedAtMillis", 0L),
                createdAtMillis = obj.optLong("createdAtMillis", 0L),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }
    }

    private suspend fun writeAssets(list: List<UserAssetRecord>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("userId", a.userId)
                    .put("name", a.name)
                    .put("category", a.category)
                    .put("fileType", a.fileType)
                    .put("keywords", a.keywords)
                    .put("strokeJson", a.strokeJson)
                    .put("imageBase64", a.imageBase64)
                    .put("favorite", a.favorite)
                    .put("lastUsedAtMillis", a.lastUsedAtMillis)
                    .put("createdAtMillis", a.createdAtMillis)
                    .put("updatedAtMillis", a.updatedAtMillis)
            )
        }
        writeTextAtomic(assetsFile, arr.toString())
    }

    private fun readNotifications(): List<UserNotification> {
        val arr = readJsonArray(notificationsFile) ?: return emptyList()
        return List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            UserNotification(
                id = obj.optString("id"),
                userId = obj.optString("userId"),
                title = obj.optString("title"),
                message = obj.optString("message"),
                kind = obj.optString("kind", "INFO"),
                read = obj.optBoolean("read", false),
                createdAtMillis = obj.optLong("createdAtMillis", 0L)
            )
        }
    }

    private suspend fun writeNotifications(list: List<UserNotification>) {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("userId", n.userId)
                    .put("title", n.title)
                    .put("message", n.message)
                    .put("kind", n.kind)
                    .put("read", n.read)
                    .put("createdAtMillis", n.createdAtMillis)
            )
        }
        writeTextAtomic(notificationsFile, arr.toString())
    }

    private fun readShowcases(): List<PublicShowcase> {
        val arr = readJsonArray(showcasesFile) ?: return emptyList()
        return List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            PublicShowcase(
                id = obj.optString("id"),
                authorUid = obj.optString("authorUid"),
                authorName = obj.optString("authorName"),
                title = obj.optString("title"),
                category = obj.optString("category", "Character"),
                fps = obj.optLong("fps", 12L),
                frameCount = obj.optLong("frameCount", 1L),
                likeCount = obj.optLong("likeCount", 0L),
                published = obj.optBoolean("published", true),
                accentHex = obj.optString("accentHex", "#7C5CFC"),
                sceneJson = obj.optString("sceneJson"),
                createdAtMillis = obj.optLong("createdAtMillis", 0L),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }
    }

    private suspend fun writeShowcases(list: List<PublicShowcase>) {
        val arr = JSONArray()
        list.forEach { sc ->
            arr.put(
                JSONObject()
                    .put("id", sc.id)
                    .put("authorUid", sc.authorUid)
                    .put("authorName", sc.authorName)
                    .put("title", sc.title)
                    .put("category", sc.category)
                    .put("fps", sc.fps)
                    .put("frameCount", sc.frameCount)
                    .put("likeCount", sc.likeCount)
                    .put("published", sc.published)
                    .put("accentHex", sc.accentHex)
                    .put("sceneJson", sc.sceneJson)
                    .put("createdAtMillis", sc.createdAtMillis)
                    .put("updatedAtMillis", sc.updatedAtMillis)
            )
        }
        writeTextAtomic(showcasesFile, arr.toString())
    }

    private fun readVersions(): List<ProjectVersionRecord> {
        val arr = readJsonArray(versionsFile) ?: return emptyList()
        return List(arr.length()) { i ->
            val obj = arr.getJSONObject(i)
            ProjectVersionRecord(
                id = obj.optString("id"),
                projectId = obj.optString("projectId"),
                label = obj.optString("label", "Snapshot"),
                timestampMillis = obj.optLong("timestampMillis", 0L),
                frameCount = obj.optInt("frameCount", 1),
                sceneJson = obj.optString("sceneJson")
            )
        }
    }

    private suspend fun writeVersions(list: List<ProjectVersionRecord>) {
        val arr = JSONArray()
        list.forEach { v ->
            arr.put(
                JSONObject()
                    .put("id", v.id)
                    .put("projectId", v.projectId)
                    .put("label", v.label)
                    .put("timestampMillis", v.timestampMillis)
                    .put("frameCount", v.frameCount)
                    .put("sceneJson", v.sceneJson)
            )
        }
        writeTextAtomic(versionsFile, arr.toString())
    }
}
