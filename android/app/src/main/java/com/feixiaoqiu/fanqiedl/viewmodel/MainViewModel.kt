package com.feixiaoqiu.fanqiedl.viewmodel

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.feixiaoqiu.fanqiedl.data.AppContainer
import com.feixiaoqiu.fanqiedl.data.ApkVerifier
import com.feixiaoqiu.fanqiedl.data.BackgroundMode
import com.feixiaoqiu.fanqiedl.data.BackgroundScale
import com.feixiaoqiu.fanqiedl.data.BookInfo
import com.feixiaoqiu.fanqiedl.data.BookLinkParser
import com.feixiaoqiu.fanqiedl.data.BookSummary
import com.feixiaoqiu.fanqiedl.data.ChapterContent
import com.feixiaoqiu.fanqiedl.data.ChapterRef
import com.feixiaoqiu.fanqiedl.data.CustomBackground
import com.feixiaoqiu.fanqiedl.data.DefaultNodes
import com.feixiaoqiu.fanqiedl.data.DownloadHistoryEntry
import com.feixiaoqiu.fanqiedl.data.DownloadProgress
import com.feixiaoqiu.fanqiedl.data.DownloadRequest
import com.feixiaoqiu.fanqiedl.data.DownloadResult
import com.feixiaoqiu.fanqiedl.data.DownloadSource
import com.feixiaoqiu.fanqiedl.data.ExportFormat
import com.feixiaoqiu.fanqiedl.data.NoEnabledNodeException
import com.feixiaoqiu.fanqiedl.data.NodeConfig
import com.feixiaoqiu.fanqiedl.data.ReleaseAsset
import com.feixiaoqiu.fanqiedl.data.UpdateChecker
import com.feixiaoqiu.fanqiedl.data.VersionLogic
import com.feixiaoqiu.fanqiedl.UpdateDownloadService
import com.feixiaoqiu.fanqiedl.UpdateDownloadState
import com.feixiaoqiu.fanqiedl.BookDownloadService
import com.feixiaoqiu.fanqiedl.BookDownloadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

enum class NodeProbePhase {
    Idle,
    Probing,
    Ok,
    Fail,
    Timeout,
}

data class NodeProbeInfo(
    val phase: NodeProbePhase = NodeProbePhase.Idle,
    val latencyMs: Long? = null,
    val error: String? = null,
)

data class MainUiState(
    val query: String = "",
    val searching: Boolean = false,
    val loadingMore: Boolean = false,
    val books: List<BookSummary> = emptyList(),
    val searchError: String? = null,
    val searchHasMore: Boolean = false,
    val searchNextOffset: Int = 0,
    val lastSearchQuery: String = "",
    val hitokoto: String = "",
    val selected: BookSummary? = null,
    val detail: BookInfo? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val showDownloadOptions: Boolean = false,
    val startChapter: String = "",
    val endChapter: String = "",
    val resume: Boolean = true,
    val exportFormat: ExportFormat = ExportFormat.TXT,
    val downloadConcurrency: Int = 5,
    val downloadRetries: Int = 2,
    val downloadHistory: List<DownloadHistoryEntry> = emptyList(),
    val autoParseClipboard: Boolean = true,
    val clipboardBookId: String? = null,
    val downloading: Boolean = false,
    val downloadProgress: DownloadProgress? = null,
    val downloadResult: DownloadResult? = null,
    val snackbar: String? = null,
    val nodes: List<NodeConfig> = emptyList(),
    val hitokotoUrl: String = DefaultNodes.DEFAULT_HITOKOTO,
    val probeMessage: String? = null,
    val nodeProbes: Map<String, NodeProbeInfo> = emptyMap(),
    val probingAll: Boolean = false,
    val backgroundMode: BackgroundMode = BackgroundMode.DEFAULT,
    val backgroundApiUrl: String = "",
    val backgroundImageUrl: String = "",
    val backgroundDisplayUrl: String = DefaultNodes.DEFAULT_BACKGROUND_API,
    val customBackgrounds: List<CustomBackground> = emptyList(),
    val selectedCustomBgId: String? = null,
    val reading: Boolean = false,
    val readerTitle: String = "",
    val readerChapters: List<ChapterRef> = emptyList(),
    val readerIndex: Int = 0,
    val readerContent: ChapterContent? = null,
    val readerLoading: Boolean = false,
    val readerError: String? = null,
    val showCatalog: Boolean = false,
    val appVersionName: String = "",
    val appVersionCode: Int = 0,
    val updateChecking: Boolean = false,
    val updateMessage: String? = null,
    val latestReleaseUrl: String? = null,
    val latestVersionTag: String? = null,
    val latestReleaseBody: String? = null,
    val updateAvailable: Boolean = false,
    val r18Accepted: Boolean = false,
    val r18HiddenEnabled: Boolean = false,
    val releaseAssets: List<ReleaseAsset> = emptyList(),
    val matchingAsset: ReleaseAsset? = null,
    val updateDownloading: Boolean = false,
    val updateDownloadProgress: Float = 0f,
    val updateDownloadMessage: String? = null,
    val downloadSources: List<DownloadSource> = DefaultNodes.DOWNLOAD_SOURCES,
    val backgroundScale: BackgroundScale = BackgroundScale.FIT,
    val backgroundCropBlur: Float = 0f,
    val autoUpdateCheck: Boolean = true,
    val showHomeUpdate: Boolean = false,
    val showApkExistsPrompt: Boolean = false,
    val cachedApkFile: String? = null,
    val backgroundDownloading: Boolean = false,
    val backgroundProgress: DownloadProgress? = null,
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(
        MainUiState(
            appVersionName = container.appVersionName,
            appVersionCode = container.appVersionCode,
        ),
    )
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    private var downloadJob: Job? = null
    private var searchJob: Job? = null
    private var activeRequest: DownloadRequest? = null
    /** 前台下载被主动移交给后台服务时，不提示"已取消" */
    private var handoffToBackground = false
    private var hitokotoJob: Job? = null
    private var readerJob: Job? = null
    private var updateJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var probeAllJob: Job? = null
    private var r18ResolveJob: Job? = null
    private var customApiResolveJob: Job? = null
    private var clipboardChecked = false

    init {
        viewModelScope.launch {
            container.settings.ensureDefaultMirrors()
        }
        viewModelScope.launch {
            container.settings.nodesFlow.collect { nodes ->
                _ui.update { s ->
                    val keep = s.nodeProbes.filterKeys { id -> nodes.any { it.id == id } }
                    s.copy(nodes = nodes, nodeProbes = keep)
                }
            }
        }
        viewModelScope.launch {
            container.settings.selectedCustomBgFlow.collect { id ->
                _ui.update { it.copy(selectedCustomBgId = id) }
            }
        }
        viewModelScope.launch {
            container.settings.customBackgroundsFlow.collect { bgs ->
                val selId = _ui.value.selectedCustomBgId
                if (selId != null && bgs.none { it.id == selId }) {
                    // 已选中的自定义背景被删了，回退默认（副作用放在 update 之外，避免 CAS 重试重复执行）
                    container.settings.setBackground(BackgroundMode.DEFAULT, "", "")
                    container.settings.setSelectedCustomBg(null)
                    _ui.update {
                        it.copy(
                            customBackgrounds = bgs,
                            backgroundMode = BackgroundMode.DEFAULT,
                            selectedCustomBgId = null,
                            backgroundDisplayUrl = DefaultNodes.DEFAULT_BACKGROUND_API,
                        )
                    }
                } else {
                    _ui.update { it.copy(customBackgrounds = bgs) }
                }
            }
        }
        viewModelScope.launch {
            container.settings.hitokotoUrlFlow.collect { url ->
                _ui.update { it.copy(hitokotoUrl = url) }
            }
        }
        viewModelScope.launch {
            container.settings.customDownloadSourcesFlow.collect { customSources ->
                _ui.update {
                    it.copy(
                        downloadSources = customSources + DefaultNodes.DOWNLOAD_SOURCES,
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                container.settings.backgroundModeFlow.distinctUntilChanged(),
                container.settings.backgroundApiUrlFlow.distinctUntilChanged(),
                container.settings.backgroundImageUrlFlow.distinctUntilChanged(),
            ) { mode, api, image -> Triple(mode, api, image) }
                .distinctUntilChanged()
                .collect { (mode, api, image) ->
                if (mode == BackgroundMode.R18) {
                    _ui.update {
                        it.copy(
                            backgroundMode = mode,
                            backgroundApiUrl = api,
                            backgroundImageUrl = image,
                            backgroundDisplayUrl = cacheBust(DefaultNodes.R18_BACKGROUND_API),
                        )
                    }
                    launchR18Resolve()
                } else if (mode == BackgroundMode.CUSTOM_API) {
                    _ui.update {
                        it.copy(
                            backgroundMode = mode,
                            backgroundApiUrl = api,
                            backgroundImageUrl = image,
                            backgroundDisplayUrl = cacheBust(api),
                        )
                    }
                    launchCustomApiResolve()
                } else {
                    _ui.update {
                        it.copy(
                            backgroundMode = mode,
                            backgroundApiUrl = api,
                            backgroundImageUrl = image,
                            backgroundDisplayUrl = resolveBackgroundUrl(mode, api, image, bust = false),
                        )
                    }
                }
            }
        }
        startHitokotoLoop()
        // 收集自动检查更新开关
        viewModelScope.launch {
            container.settings.autoUpdateCheckFlow.distinctUntilChanged().collect { enabled ->
                _ui.update { it.copy(autoUpdateCheck = enabled) }
                if (enabled) checkForUpdate(silent = true)
            }
        }
        viewModelScope.launch {
            container.settings.r18AcceptedFlow.collect { accepted ->
                _ui.update { it.copy(r18Accepted = accepted) }
            }
        }
        viewModelScope.launch {
            container.settings.r18HiddenEnabledFlow.collect { enabled ->
                _ui.update { it.copy(r18HiddenEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            container.settings.backgroundScaleFlow.collect { scale ->
                _ui.update { it.copy(backgroundScale = scale) }
            }
        }
        viewModelScope.launch {
            container.settings.backgroundCropBlurFlow.collect { blur ->
                _ui.update { it.copy(backgroundCropBlur = blur) }
            }
        }
        viewModelScope.launch {
            container.settings.downloadConcurrencyFlow.collect { n ->
                _ui.update { it.copy(downloadConcurrency = n) }
            }
        }
        viewModelScope.launch {
            container.settings.downloadRetriesFlow.collect { n ->
                _ui.update { it.copy(downloadRetries = n) }
            }
        }
        viewModelScope.launch {
            container.settings.autoParseClipboardFlow.collect { enabled ->
                _ui.update { it.copy(autoParseClipboard = enabled) }
                if (enabled) checkClipboardOnce()
            }
        }
        viewModelScope.launch {
            container.history.entries.collect { list ->
                _ui.update { it.copy(downloadHistory = list) }
            }
        }
        viewModelScope.launch {
            UpdateDownloadState.downloading.collect { downloading ->
                val wasDownloading = _ui.value.updateDownloading
                _ui.update { it.copy(updateDownloading = downloading) }
                if (wasDownloading && !downloading) {
                    _ui.update { it.copy(showHomeUpdate = false) }
                }
            }
        }
        viewModelScope.launch {
            UpdateDownloadState.progress.collect { pct ->
                _ui.update { it.copy(updateDownloadProgress = pct) }
            }
        }
        viewModelScope.launch {
            UpdateDownloadState.message.collect { msg ->
                _ui.update { it.copy(updateDownloadMessage = msg) }
            }
        }
        viewModelScope.launch {
            BookDownloadState.running.collect { running ->
                _ui.update { it.copy(backgroundDownloading = running) }
            }
        }
        viewModelScope.launch {
            BookDownloadState.progress.collect { p ->
                _ui.update { it.copy(backgroundProgress = p) }
            }
        }
        viewModelScope.launch {
            BookDownloadState.result.collect { r ->
                if (r != null) {
                    BookDownloadState.consumeResult()
                    _ui.update {
                        it.copy(
                            downloadResult = r,
                            backgroundProgress = null,
                            snackbar = r.message,
                        )
                    }
                }
            }
        }
    }

    private fun resolveBackgroundUrl(
        mode: BackgroundMode,
        apiUrl: String,
        imageUrl: String,
        bust: Boolean,
    ): String {
        return when (mode) {
            BackgroundMode.DEFAULT -> {
                val base = DefaultNodes.DEFAULT_BACKGROUND_API
                if (bust) cacheBust(base) else base
            }
            BackgroundMode.R18 -> {
                val base = DefaultNodes.R18_BACKGROUND_API
                if (bust) cacheBust(base) else base
            }
            BackgroundMode.CUSTOM_API -> {
                val id = _ui.value.selectedCustomBgId
                val bg = if (id != null) _ui.value.customBackgrounds.find { it.id == id } else null
                val base = bg?.url?.trim().orEmpty().ifEmpty { DefaultNodes.DEFAULT_BACKGROUND_API }
                if (bust) cacheBust(base) else base
            }
            BackgroundMode.CUSTOM_IMAGE -> {
                val local = container.backgroundImages.localPathOrEmpty()
                when {
                    local.isNotBlank() -> "file://$local"
                    imageUrl.isNotBlank() -> {
                        val p = imageUrl.trim()
                        if (p.startsWith("file://") || p.startsWith("http")) p
                        else "file://$p"
                    }
                    else -> ""
                }
            }
        }
    }

    /** Coil 可直接加载的背景 model（File / URL 字符串） */
    fun backgroundModel(pathOrUrl: String): Any? {
        return container.backgroundImages.displayModel(pathOrUrl)
    }

    private fun cacheBust(url: String): String {
        val sep = if (url.contains("?")) "&" else "?"
        return url + sep + "_t=" + System.currentTimeMillis()
    }

    private fun launchR18Resolve() {
        r18ResolveJob?.cancel()
        r18ResolveJob = viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                container.r18Resolver.resolve()
            }
            val s = _ui.value
            if (s.backgroundMode != BackgroundMode.R18) return@launch
            val finalUrl = if (resolved != DefaultNodes.R18_BACKGROUND_API) {
                // JSON 解析成功返回的具体图片 URL，无需 cache-bust
                resolved
            } else {
                // 回退到直接出图 API
                cacheBust(DefaultNodes.R18_BACKGROUND_API)
            }
            _ui.update { it.copy(backgroundDisplayUrl = finalUrl) }
        }
    }

    private fun launchCustomApiResolve() {
        val apiUrl = _ui.value.backgroundApiUrl.trim()
        if (apiUrl.isBlank()) return
        customApiResolveJob?.cancel()
        customApiResolveJob = viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) {
                container.jsonResolver.resolve(apiUrl)
            }
            val s = _ui.value
            if (s.backgroundMode != BackgroundMode.CUSTOM_API) return@launch
            resolved?.let { url ->
                _ui.update { it.copy(backgroundDisplayUrl = url) }
            }
        }
    }

    private fun startHitokotoLoop() {
        hitokotoJob?.cancel()
        hitokotoJob = viewModelScope.launch {
            while (isActive) {
                val url = _ui.value.hitokotoUrl
                val text = withContext(Dispatchers.IO) {
                    container.hitokoto.fetchOrFallback(url)
                }
                _ui.update { it.copy(hitokoto = text) }
                delay(HITOKOTO_INTERVAL_MS)
            }
        }
    }

    fun onQueryChange(q: String) {
        _ui.update { it.copy(query = q) }
    }

    fun consumeSnackbar() {
        _ui.update { it.copy(snackbar = null) }
    }

    fun refreshHitokoto() {
        viewModelScope.launch {
            val url = _ui.value.hitokotoUrl
            val text = withContext(Dispatchers.IO) {
                container.hitokoto.fetchOrFallback(url)
            }
            _ui.update { it.copy(hitokoto = text) }
        }
    }

    fun search(exampleIfEmpty: Boolean = true) {
        // 连点搜索会并发请求，旧结果可能覆盖新结果，先取消上一次
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            var q = _ui.value.query.trim()
            if (q.isEmpty() && exampleIfEmpty) {
                q = "抽象职校生存手册"
                _ui.update { it.copy(query = q) }
            }
            if (q.isEmpty()) return@launch
            // 粘贴番茄书籍链接或纯书籍 ID 时直接进详情，不当关键词搜
            BookLinkParser.parse(q)?.let { bookId ->
                _ui.update { it.copy(searching = false, query = bookId) }
                openDetail(BookSummary(bookId = bookId, title = ""))
                return@launch
            }
            _ui.update {
                it.copy(
                    searching = true,
                    searchError = null,
                    books = emptyList(),
                    searchHasMore = false,
                    searchNextOffset = 0,
                    lastSearchQuery = q,
                )
            }
            try {
                val page = withContext(Dispatchers.IO) { container.client.search(q, 0) }
                _ui.update {
                    it.copy(
                        searching = false,
                        books = page.books,
                        searchNextOffset = page.nextOffset,
                        searchHasMore = page.hasMore,
                        searchError = if (page.books.isEmpty()) "未找到相关书籍" else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoEnabledNodeException) {
                _ui.update {
                    it.copy(searching = false, searchError = e.message, snackbar = e.message)
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        searching = false,
                        searchError = "搜索失败：${e.message ?: e}",
                        books = emptyList(),
                    )
                }
            }
        }
    }

    fun loadMoreSearch() {
        val s = _ui.value
        if (s.searching || s.loadingMore || !s.searchHasMore || s.lastSearchQuery.isBlank()) return
        viewModelScope.launch {
            _ui.update { it.copy(loadingMore = true) }
            try {
                val page = withContext(Dispatchers.IO) {
                    container.client.search(s.lastSearchQuery, s.searchNextOffset)
                }
                // 期间用户已发起新搜索，丢弃这一页旧结果
                if (_ui.value.lastSearchQuery != s.lastSearchQuery) {
                    _ui.update { it.copy(loadingMore = false) }
                    return@launch
                }
                val merged = (s.books + page.books).distinctBy { it.bookId }
                _ui.update {
                    it.copy(
                        loadingMore = false,
                        books = merged,
                        searchNextOffset = page.nextOffset,
                        searchHasMore = page.hasMore && page.books.isNotEmpty(),
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        loadingMore = false,
                        snackbar = "加载更多失败：${e.message ?: e}",
                    )
                }
            }
        }
    }

    fun openDetail(book: BookSummary) {
        _ui.update {
            it.copy(
                selected = book,
                detail = null,
                detailLoading = true,
                detailError = null,
            )
        }
        viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) { container.client.info(book.bookId) }
                _ui.update { it.copy(detailLoading = false, detail = info) }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        detailLoading = false,
                        detail = BookInfo(book.bookId, book.title, book.author, book.description),
                        detailError = e.message,
                    )
                }
            }
        }
    }

    fun closeDetail() {
        _ui.update {
            it.copy(
                selected = null,
                detail = null,
                detailError = null,
                showDownloadOptions = false,
            )
        }
    }

    fun clearSearch() {
        _ui.update {
            it.copy(
                query = "",
                books = emptyList(),
                searchError = null,
                searchHasMore = false,
                searchNextOffset = 0,
                lastSearchQuery = "",
            )
        }
    }

    fun openDownloadOptions() {
        _ui.update { it.copy(showDownloadOptions = true, startChapter = "", endChapter = "", resume = true) }
    }

    fun closeDownloadOptions() {
        _ui.update { it.copy(showDownloadOptions = false) }
    }

    fun setStartChapter(v: String) = _ui.update { it.copy(startChapter = v.filter { c -> c.isDigit() }) }
    fun setEndChapter(v: String) = _ui.update { it.copy(endChapter = v.filter { c -> c.isDigit() }) }
    fun setResume(v: Boolean) = _ui.update { it.copy(resume = v) }
    fun setExportFormat(v: ExportFormat) = _ui.update { it.copy(exportFormat = v) }
    fun setDownloadConcurrency(n: Int) {
        _ui.update { it.copy(downloadConcurrency = n.coerceIn(1, 8)) }
        viewModelScope.launch { container.settings.setDownloadConcurrency(n) }
    }

    fun setDownloadRetries(n: Int) {
        _ui.update { it.copy(downloadRetries = n.coerceIn(0, 5)) }
        viewModelScope.launch { container.settings.setDownloadRetries(n) }
    }

    fun toggleAutoParseClipboard() {
        val next = !_ui.value.autoParseClipboard
        _ui.update { it.copy(autoParseClipboard = next) }
        viewModelScope.launch { container.settings.setAutoParseClipboard(next) }
    }

    fun removeDownloadHistory(id: String) {
        viewModelScope.launch { container.history.remove(id) }
    }

    fun clearDownloadHistory() {
        viewModelScope.launch { container.history.clear() }
    }

    fun dismissClipboardPrompt() {
        _ui.update { it.copy(clipboardBookId = null) }
    }

    fun openClipboardBook() {
        val id = _ui.value.clipboardBookId ?: return
        _ui.update { it.copy(clipboardBookId = null) }
        openDetail(BookSummary(bookId = id, title = ""))
    }

    private fun checkClipboardOnce() {
        if (clipboardChecked) return
        clipboardChecked = true
        val id = readClipboardBookId() ?: return
        // 用户已经在看某本书时不打扰
        if (_ui.value.selected == null) {
            _ui.update { it.copy(clipboardBookId = id) }
        }
    }

    private fun readClipboardBookId(): String? {
        return try {
            val cm = container.appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip ?: return null
            if (clip.itemCount == 0) return null
            BookLinkParser.parse(clip.getItemAt(0).coerceToText(container.appContext)?.toString())
        } catch (_: Exception) {
            null
        }
    }

    fun openReader() {
        val book = _ui.value.selected ?: return
        val title = _ui.value.detail?.title ?: book.title
        readerJob?.cancel()
        _ui.update {
            it.copy(
                reading = true,
                readerTitle = title,
                readerChapters = emptyList(),
                readerIndex = 0,
                readerContent = null,
                readerLoading = true,
                readerError = null,
                showCatalog = false,
            )
        }
        readerJob = viewModelScope.launch {
            try {
                val chapters = withContext(Dispatchers.IO) { container.client.catalog(book.bookId) }
                if (chapters.isEmpty()) {
                    _ui.update {
                        it.copy(readerLoading = false, readerError = "目录为空")
                    }
                    return@launch
                }
                _ui.update { it.copy(readerChapters = chapters, readerIndex = 0) }
                loadChapterAt(0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(readerLoading = false, readerError = e.message ?: "打开阅读失败")
                }
            }
        }
    }

    fun closeReader() {
        readerJob?.cancel()
        readerJob = null
        _ui.update {
            it.copy(
                reading = false,
                readerContent = null,
                readerChapters = emptyList(),
                readerError = null,
                readerLoading = false,
                showCatalog = false,
            )
        }
    }

    fun toggleCatalog(show: Boolean) {
        _ui.update { it.copy(showCatalog = show) }
    }

    fun goChapter(index: Int) {
        val chapters = _ui.value.readerChapters
        if (index !in chapters.indices) return
        loadChapterAt(index)
    }

    fun retryChapter() {
        val s = _ui.value
        if (s.readerIndex in s.readerChapters.indices) {
            loadChapterAt(s.readerIndex)
        } else {
            openReader()
        }
    }

    fun prevChapter() {
        val i = _ui.value.readerIndex
        if (i > 0) loadChapterAt(i - 1)
    }

    fun nextChapter() {
        val i = _ui.value.readerIndex
        val max = _ui.value.readerChapters.lastIndex
        if (i < max) loadChapterAt(i + 1)
    }

    private fun loadChapterAt(index: Int) {
        val chapters = _ui.value.readerChapters
        if (index !in chapters.indices) return
        val ch = chapters[index]
        readerJob?.cancel()
        _ui.update {
            it.copy(
                readerIndex = index,
                readerLoading = true,
                readerError = null,
                showCatalog = false,
            )
        }
        readerJob = viewModelScope.launch {
            try {
                val content = withContext(Dispatchers.IO) { container.client.content(ch.itemId) }
                val title = content.title.ifBlank { ch.title }
                _ui.update {
                    it.copy(
                        readerLoading = false,
                        readerContent = content.copy(title = title),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        readerLoading = false,
                        readerContent = null,
                        readerError = e.message ?: "正文加载失败",
                    )
                }
            }
        }
    }

    fun startDownload(background: Boolean = false) {
        val book = _ui.value.selected ?: return
        val start = _ui.value.startChapter.toIntOrNull() ?: 0
        val end = _ui.value.endChapter.toIntOrNull() ?: 0
        val request = DownloadRequest(
            bookId = book.bookId,
            title = book.title,
            startChapter = start,
            endChapter = end,
            resume = if (background) true else _ui.value.resume,
            format = _ui.value.exportFormat,
            concurrency = _ui.value.downloadConcurrency,
            retries = _ui.value.downloadRetries,
            coverUrl = book.coverUrl,
        )
        activeRequest = request
        handoffToBackground = background
        // 同一时间只允许一个下载任务，避免前后台两路同时写缓存
        if (BookDownloadState.running.value) {
            BookDownloadService.cancel(container.appContext)
        }
        downloadJob?.cancel()
        downloadJob = null
        _ui.update {
            it.copy(
                downloading = false,
                downloadProgress = null,
                downloadResult = null,
                showDownloadOptions = false,
            )
        }

        if (background) {
            // 交给前台服务，退出界面也能继续下
            BookDownloadService.start(container.appContext, request)
            _ui.update { it.copy(snackbar = "已转入后台下载，通知栏可查看进度") }
            return
        }

        _ui.update {
            it.copy(
                downloading = true,
                downloadProgress = DownloadProgress(0, 0, "准备中…", 0),
            )
        }
        downloadJob = viewModelScope.launch {
            try {
                container.downloads.download(request).collect { event ->
                    when (event) {
                        is DownloadProgress -> _ui.update { it.copy(downloadProgress = event) }
                        is DownloadResult -> _ui.update {
                            it.copy(
                                downloading = false,
                                downloadProgress = null,
                                downloadResult = event,
                                snackbar = event.message,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                if (!handoffToBackground) {
                    _ui.update {
                        it.copy(
                            downloading = false,
                            downloadProgress = null,
                            snackbar = "已取消下载",
                        )
                    }
                }
            } catch (e: NoEnabledNodeException) {
                _ui.update {
                    it.copy(downloading = false, downloadProgress = null, snackbar = e.message)
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        downloading = false,
                        downloadProgress = null,
                        snackbar = "下载失败：${e.message ?: e}",
                    )
                }
            }
        }
    }

    /** 前台下载进行中 → 转入后台服务（靠章节缓存续传，不会从头再来） */
    fun moveDownloadToBackground() {
        val request = activeRequest
        if (request == null || downloadJob?.isActive != true) return
        handoffToBackground = true
        downloadJob?.cancel()
        downloadJob = null
        _ui.update {
            it.copy(
                downloading = false,
                downloadProgress = null,
                snackbar = "已转入后台下载，通知栏可查看进度",
            )
        }
        BookDownloadService.start(container.appContext, request.copy(resume = true))
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        if (BookDownloadState.running.value) {
            BookDownloadService.cancel(container.appContext)
        }
        _ui.update {
            it.copy(downloading = false, downloadProgress = null, backgroundProgress = null)
        }
    }

    fun dismissDownloadResult() {
        _ui.update { it.copy(downloadResult = null) }
    }

    fun setHitokotoUrl(url: String) {
        _ui.update { it.copy(hitokotoUrl = url) }
    }

    fun acceptR18() {
        viewModelScope.launch {
            container.settings.setR18Accepted()
            container.settings.enableR18Hidden()
        }
    }

    fun setBackgroundScale(scale: BackgroundScale) {
        viewModelScope.launch {
            container.settings.setBackgroundScale(scale)
        }
    }

    fun setBackgroundCropBlur(blur: Float) {
        viewModelScope.launch {
            container.settings.setBackgroundCropBlur(blur)
        }
    }

    fun setBackgroundMode(mode: BackgroundMode) {
        viewModelScope.launch {
            val s = _ui.value
            val imagePath = when (mode) {
                BackgroundMode.CUSTOM_IMAGE ->
                    container.backgroundImages.localPathOrEmpty().ifBlank { s.backgroundImageUrl }
                else -> s.backgroundImageUrl
            }
            container.settings.setBackground(
                mode = mode,
                apiUrl = s.backgroundApiUrl,
                imageUrl = imagePath,
            )
            _ui.update {
                it.copy(
                    backgroundMode = mode,
                    selectedCustomBgId = if (mode == BackgroundMode.CUSTOM_API) it.selectedCustomBgId else null,
                    backgroundImageUrl = imagePath,
                    backgroundDisplayUrl = if (mode == BackgroundMode.R18) {
                        it.backgroundDisplayUrl
                    } else {
                        resolveBackgroundUrl(mode, s.backgroundApiUrl, imagePath, bust = true)
                    },
                )
            }
        }
    }

    fun selectCustomBackground(id: String) {
        viewModelScope.launch {
            val s = _ui.value
            val bg = s.customBackgrounds.find { it.id == id }
            val apiUrl = bg?.url?.trim().orEmpty()
            container.settings.setBackground(
                mode = BackgroundMode.CUSTOM_API,
                apiUrl = apiUrl,
                imageUrl = s.backgroundImageUrl,
            )
            container.settings.setSelectedCustomBg(id)
            _ui.update {
                it.copy(
                    backgroundMode = BackgroundMode.CUSTOM_API,
                    selectedCustomBgId = id,
                    backgroundApiUrl = apiUrl,
                    backgroundDisplayUrl = resolveBackgroundUrl(
                        BackgroundMode.CUSTOM_API, apiUrl, s.backgroundImageUrl, bust = true,
                    ),
                )
            }
        }
    }

    fun addCustomBackground(name: String, url: String) {
        viewModelScope.launch {
            val s = _ui.value
            val bg = container.settings.addCustomBg(name, url)
            container.settings.setBackground(
                mode = BackgroundMode.CUSTOM_API,
                apiUrl = bg.url.trim(),
                imageUrl = s.backgroundImageUrl,
            )
            container.settings.setSelectedCustomBg(bg.id)
            _ui.update {
                it.copy(
                    backgroundMode = BackgroundMode.CUSTOM_API,
                    selectedCustomBgId = bg.id,
                    backgroundApiUrl = bg.url.trim(),
                    backgroundDisplayUrl = resolveBackgroundUrl(
                        BackgroundMode.CUSTOM_API, bg.url.trim(), s.backgroundImageUrl, bust = true,
                    ),
                )
            }
        }
    }

    fun moveCustomBackground(id: String, delta: Int) {
        viewModelScope.launch {
            container.settings.moveCustomBg(id, delta)
        }
    }

    fun removeCustomBackground(id: String) {
        viewModelScope.launch {
            container.settings.removeCustomBg(id)
        }
    }

    fun updateCustomBackground(id: String, name: String, url: String) {
        viewModelScope.launch {
            container.settings.updateCustomBg(id, name, url)
        }
    }

    fun setBackgroundApiUrl(url: String) {
        _ui.update { it.copy(backgroundApiUrl = url) }
    }

    fun setBackgroundImageUrl(url: String) {
        _ui.update { it.copy(backgroundImageUrl = url) }
    }

    fun importLocalBackground(uri: Uri) {
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    container.backgroundImages.saveFromUri(uri)
                }
                container.settings.setBackground(
                    mode = BackgroundMode.CUSTOM_IMAGE,
                    apiUrl = _ui.value.backgroundApiUrl,
                    imageUrl = path,
                )
                _ui.update {
                    it.copy(
                        backgroundMode = BackgroundMode.CUSTOM_IMAGE,
                        backgroundImageUrl = path,
                        backgroundDisplayUrl = "file://$path",
                        snackbar = "本地背景已保存",
                    )
                }
            } catch (e: Exception) {
                _ui.update { it.copy(snackbar = "导入失败：${e.message ?: "未知错误"}") }
            }
        }
    }

    fun clearLocalBackground() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.backgroundImages.clear() }
            container.settings.setBackground(
                mode = BackgroundMode.DEFAULT,
                apiUrl = _ui.value.backgroundApiUrl,
                imageUrl = "",
            )
            _ui.update {
                it.copy(
                    backgroundMode = BackgroundMode.DEFAULT,
                    backgroundImageUrl = "",
                    backgroundDisplayUrl = resolveBackgroundUrl(
                        BackgroundMode.DEFAULT,
                        it.backgroundApiUrl,
                        "",
                        bust = true,
                    ),
                    snackbar = "已清除本地背景，恢复默认图床",
                )
            }
        }
    }

    fun saveBackground() {
        viewModelScope.launch {
            val s = _ui.value
            when (s.backgroundMode) {
                BackgroundMode.CUSTOM_API -> {
                    if (s.backgroundApiUrl.isNotBlank() && !DefaultNodes.isValidHttpUrl(s.backgroundApiUrl)) {
                        _ui.update { it.copy(snackbar = "请输入有效的图床 API 地址") }
                        return@launch
                    }
                }
                BackgroundMode.CUSTOM_IMAGE -> {
                    val hasLocal = container.backgroundImages.hasLocal() ||
                        s.backgroundImageUrl.isNotBlank()
                    if (!hasLocal) {
                        _ui.update { it.copy(snackbar = "请先从相册选择一张图片") }
                        return@launch
                    }
                }
                BackgroundMode.DEFAULT -> Unit
                BackgroundMode.R18 -> Unit
            }
            val imagePath = when (s.backgroundMode) {
                BackgroundMode.CUSTOM_IMAGE ->
                    container.backgroundImages.localPathOrEmpty().ifBlank { s.backgroundImageUrl }
                else -> s.backgroundImageUrl
            }
            container.settings.setBackground(
                mode = s.backgroundMode,
                apiUrl = s.backgroundApiUrl,
                imageUrl = imagePath,
            )
            _ui.update {
                it.copy(
                    backgroundImageUrl = imagePath,
                    backgroundDisplayUrl = resolveBackgroundUrl(
                        s.backgroundMode,
                        s.backgroundApiUrl,
                        imagePath,
                        bust = true,
                    ),
                    snackbar = "背景已保存",
                )
            }
        }
    }

    fun refreshBackground() {
        val s = _ui.value
        when (s.backgroundMode) {
            BackgroundMode.R18 -> {
                _ui.update {
                    it.copy(backgroundDisplayUrl = cacheBust(DefaultNodes.R18_BACKGROUND_API))
                }
                launchR18Resolve()
            }
            BackgroundMode.CUSTOM_API -> {
                _ui.update {
                    it.copy(backgroundDisplayUrl = cacheBust(s.backgroundApiUrl))
                }
                launchCustomApiResolve()
            }
            else -> {
                _ui.update {
                    it.copy(
                        backgroundDisplayUrl = resolveBackgroundUrl(
                            s.backgroundMode,
                            s.backgroundApiUrl,
                            s.backgroundImageUrl,
                            bust = true,
                        ),
                    )
                }
            }
        }
    }

    fun saveHitokotoUrl() {
        viewModelScope.launch {
            container.settings.setHitokotoUrl(_ui.value.hitokotoUrl)
            refreshHitokoto()
            _ui.update { it.copy(snackbar = "一言地址已保存") }
        }
    }

    fun testHitokoto() {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    container.hitokoto.fetch(_ui.value.hitokotoUrl)
                } catch (e: Exception) {
                    "失败：${e.message}"
                }
            }
            _ui.update { it.copy(hitokoto = text, snackbar = "一言测试完成") }
        }
    }

    fun addNode(baseUrl: String) {
        viewModelScope.launch {
            if (!DefaultNodes.isValidHttpUrl(baseUrl)) {
                _ui.update { it.copy(snackbar = "请输入有效的 http(s) 地址") }
                return@launch
            }
            container.settings.addNode("", baseUrl)
            _ui.update { it.copy(snackbar = "节点已添加") }
        }
    }

    fun removeNode(id: String) {
        viewModelScope.launch {
            val next = _ui.value.nodes.filterNot { it.id == id }
            if (next.isEmpty()) {
                _ui.update { it.copy(snackbar = "至少保留一个节点，或点「恢复默认」") }
                return@launch
            }
            container.settings.removeNode(id)
        }
    }

    fun updateNodeUrl(id: String, baseUrl: String) {
        viewModelScope.launch {
            if (!DefaultNodes.isValidHttpUrl(baseUrl)) {
                _ui.update { it.copy(snackbar = "请输入有效的 http(s) 地址") }
                return@launch
            }
            val n = _ui.value.nodes.find { it.id == id } ?: return@launch
            container.settings.updateNode(n.copy(baseUrl = baseUrl, enabled = true))
            _ui.update { it.copy(snackbar = "节点已更新") }
        }
    }

    fun restoreNodes() {
        viewModelScope.launch {
            container.settings.restoreDefaultNodes()
            _ui.update { it.copy(snackbar = "已恢复默认节点") }
        }
    }

    fun probeNode(baseUrl: String) {
        viewModelScope.launch {
            val node = _ui.value.nodes.find {
                DefaultNodes.normalizeBaseUrl(it.baseUrl) == DefaultNodes.normalizeBaseUrl(baseUrl)
            }
            if (node != null) {
                setProbe(node.id, NodeProbeInfo(phase = NodeProbePhase.Probing))
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { container.client.probe(baseUrl, timeoutMs = PROBE_TIMEOUT_MS) }
            }
            if (node != null) {
                applyProbeResult(node.id, result)
            }
            val msg = result.fold(
                onSuccess = { ms -> "可用 · ${formatLatency(ms)}" },
                onFailure = { e ->
                    if (isTimeout(e)) "超时（>${PROBE_TIMEOUT_MS / 1000}s）"
                    else "失败：${e.message}"
                },
            )
            _ui.update { it.copy(probeMessage = msg, snackbar = msg) }
        }
    }

    fun probeAllNodes() {
        if (probeAllJob?.isActive == true) return
        val list = _ui.value.nodes
        if (list.isEmpty()) {
            _ui.update { it.copy(snackbar = "没有可测活的节点") }
            return
        }
        probeAllJob = viewModelScope.launch {
            _ui.update { it.copy(probingAll = true, probeMessage = "一键测速中…") }
            list.forEach { node ->
                setProbe(node.id, NodeProbeInfo(phase = NodeProbePhase.Probing))
            }
            // 并发测活：单节点 10s 超时，6 个节点不会再串行等到 4 分钟
            val results = coroutineScope {
                list.map { node ->
                    async(Dispatchers.IO) {
                        node to runCatching {
                            container.client.probe(node.baseUrl, timeoutMs = PROBE_TIMEOUT_MS)
                        }
                    }
                }.awaitAll()
            }
            results.forEach { (node, result) -> applyProbeResult(node.id, result) }
            _ui.update {
                it.copy(
                    probingAll = false,
                    probeMessage = null,
                )
            }
        }
    }

    private fun setProbe(id: String, info: NodeProbeInfo) {
        _ui.update { s ->
            s.copy(nodeProbes = s.nodeProbes + (id to info))
        }
    }

    private fun applyProbeResult(id: String, result: Result<Long>) {
        result.fold(
            onSuccess = { ms ->
                setProbe(id, NodeProbeInfo(phase = NodeProbePhase.Ok, latencyMs = ms))
            },
            onFailure = { e ->
                if (isTimeout(e)) {
                    setProbe(id, NodeProbeInfo(phase = NodeProbePhase.Timeout, error = "超时"))
                } else {
                    setProbe(
                        id,
                        NodeProbeInfo(
                            phase = NodeProbePhase.Fail,
                            error = e.message?.take(40) ?: "失败",
                        ),
                    )
                }
            },
        )
    }

    private fun isTimeout(e: Throwable): Boolean {
        val msg = (e.message ?: "").lowercase()
        return e is java.net.SocketTimeoutException ||
            e is java.io.InterruptedIOException ||
            msg.contains("timeout") ||
            msg.contains("timed out")
    }

    private fun formatLatency(ms: Long): String {
        return when {
            ms <= 500L -> "${ms}ms"
            ms < 1000L -> String.format("%.2fs", ms / 1000.0)
            else -> String.format("%.1fs", ms / 1000.0)
        }
    }

    fun addCustomDownloadSource(name: String, urlTemplate: String) {
        viewModelScope.launch {
            container.settings.addCustomDownloadSource(name, urlTemplate)
        }
    }

    fun removeCustomDownloadSource(id: String) {
        viewModelScope.launch {
            container.settings.removeCustomDownloadSource(id)
        }
    }

    fun resetMirrors() {
        viewModelScope.launch {
            container.settings.resetMirrors()
        }
    }

    fun dismissHomeUpdate() {
        _ui.update { it.copy(showHomeUpdate = false) }
    }

    fun cancelApkDownload() {
        val intent = android.content.Intent(container.appContext, UpdateDownloadService::class.java)
        container.appContext.stopService(intent)
        UpdateDownloadState.reset()
        _ui.update {
            it.copy(updateDownloading = false, updateDownloadMessage = null)
        }
    }

    fun toggleAutoUpdateCheck() {
        viewModelScope.launch {
            val next = !_ui.value.autoUpdateCheck
            container.settings.setAutoUpdateCheck(next)
        }
    }

    fun downloadApk(force: Boolean = false) {
        val s = _ui.value
        val asset = s.matchingAsset ?: s.releaseAssets.firstOrNull() ?: return
        val sources = s.downloadSources.ifEmpty { DefaultNodes.DOWNLOAD_SOURCES }

        if (UpdateDownloadState.downloading.value) return

        val cacheDir = java.io.File(container.appContext.cacheDir, "update")
        cacheDir.mkdirs()

        if (!force) {
            val existingFile = java.io.File(cacheDir, asset.name)
            // 只有大小与 release 一致才算完整包，避免把上次中断的半包当安装包
            val complete = existingFile.exists() &&
                (asset.size <= 0L || existingFile.length() == asset.size)
            if (complete) {
                _ui.update { it.copy(showApkExistsPrompt = true, cachedApkFile = existingFile.absolutePath) }
                return
            }
            if (existingFile.exists()) existingFile.delete()
        }

        val orderedSources = sources.sortedBy { src ->
            if (src.urlTemplate.contains("gh.xmly.dev", ignoreCase = true)) 0 else 1
        }

        val candidates = orderedSources.map { src ->
            src to resolveSourceUrl(src.urlTemplate, asset.downloadUrl)
        }.filter { it.second.isNotBlank() }

        if (candidates.isEmpty()) {
            _ui.update { it.copy(snackbar = "没有可用的下载源") }
            return
        }

        val (firstSrc, firstUrl) = candidates.first()
        if (firstSrc.urlTemplate.contains("gh.xmly.dev", ignoreCase = true)) {
            viewModelScope.launch {
                _ui.update { it.copy(updateDownloading = true, updateDownloadProgress = 0f, updateDownloadMessage = "直连 gh.xmly.dev …") }
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val client = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).build()
                        val resp = client.newCall(Request.Builder().url(firstUrl).head().build()).execute()
                        val code = resp.code
                        resp.close()
                        code in 200..399
                    } catch (_: Exception) { false }
                }
                if (ok) {
                    _ui.update { it.copy(updateDownloadMessage = "最快：${firstSrc.name}，开始后台下载…") }
                    // 清理旧版缓存 APK
                    cacheDir.listFiles()?.filter { it.name != asset.name }?.forEach { it.delete() }
                    UpdateDownloadService.start(
                        container.appContext, firstUrl, asset.name, asset.size, asset.digest
                    )
                } else {
                    fallbackProbeSources(candidates.drop(1), asset, cacheDir)
                }
            }
            return
        }

        if (candidates.size > 1) {
            viewModelScope.launch {
                _ui.update { it.copy(updateDownloading = true, updateDownloadProgress = 0f, updateDownloadMessage = "正在测速选择最快的下载源…") }
                val probeResults = withContext(Dispatchers.IO) {
                    candidates.map { (src, url) ->
                        val latency = try {
                            val client = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).build()
                            val start = System.currentTimeMillis()
                            val resp = client.newCall(Request.Builder().url(url).head().build()).execute()
                            val elapsed = System.currentTimeMillis() - start
                            resp.close()
                            elapsed
                        } catch (_: Exception) { Long.MAX_VALUE }
                        Triple(src, url, latency)
                    }
                }
                val best = probeResults.minByOrNull { it.third }
                val finalUrl = if (best != null && best.third < Long.MAX_VALUE) {
                    val failCount = probeResults.count { it.third == Long.MAX_VALUE }
                    val suffix = if (failCount > 0) "（${failCount} 个源超时）" else ""
                    _ui.update { it.copy(updateDownloadMessage = "最快：${best.first.name}${suffix}，开始后台下载…") }
                    best.second
                } else {
                    _ui.update { it.copy(updateDownloadMessage = "测速失败，使用默认源") }
                    candidates.first().second
                }
                cacheDir.listFiles()?.filter { it.name != asset.name }?.forEach { it.delete() }
                UpdateDownloadService.start(
                    container.appContext, finalUrl, asset.name, asset.size, asset.digest
                )
            }
            return
        }

        _ui.update { it.copy(updateDownloadMessage = "开始后台下载…") }
        cacheDir.listFiles()?.filter { it.name != asset.name }?.forEach { it.delete() }
        UpdateDownloadService.start(
            container.appContext, candidates.first().second, asset.name, asset.size, asset.digest
        )
    }

    private suspend fun fallbackProbeSources(
        fallbackCandidates: List<Pair<DownloadSource, String>>,
        asset: ReleaseAsset,
        cacheDir: java.io.File,
    ) {
        if (fallbackCandidates.isEmpty()) {
            _ui.update { it.copy(updateDownloadMessage = "所有源不可用，请稍后重试", updateDownloading = false) }
            return
        }
        _ui.update { it.copy(updateDownloadMessage = "gh.xmly.dev 不可用，测速其他源…") }
        val probeResults = withContext(Dispatchers.IO) {
            fallbackCandidates.map { (src, url) ->
                val latency = try {
                    val client = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).build()
                    val start = System.currentTimeMillis()
                    val resp = client.newCall(Request.Builder().url(url).head().build()).execute()
                    val elapsed = System.currentTimeMillis() - start
                    resp.close()
                    elapsed
                } catch (_: Exception) { Long.MAX_VALUE }
                Triple(src, url, latency)
            }
        }
        val best = probeResults.minByOrNull { it.third }
        val finalUrl = if (best != null && best.third < Long.MAX_VALUE) {
            val failCount = probeResults.count { it.third == Long.MAX_VALUE }
            val suffix = if (failCount > 0) "（${failCount} 个源超时）" else ""
            _ui.update { it.copy(updateDownloadMessage = "最快：${best.first.name}${suffix}，开始后台下载…") }
            best.second
        } else {
            _ui.update { it.copy(updateDownloadMessage = "所有源测速失败，使用默认源") }
            fallbackCandidates.first().second
        }
        cacheDir.listFiles()?.filter { it.name != asset.name }?.forEach { it.delete() }
        UpdateDownloadService.start(container.appContext, finalUrl, asset.name)
    }

    fun installCachedApk() {
        val path = _ui.value.cachedApkFile ?: return
        val file = java.io.File(path)
        if (!file.exists()) {
            _ui.update { it.copy(showApkExistsPrompt = false, cachedApkFile = null) }
            downloadApk(force = true)
            return
        }
        if (!ApkVerifier.isTrustedApk(container.appContext, file.absolutePath)) {
            file.delete()
            _ui.update {
                it.copy(
                    showApkExistsPrompt = false,
                    cachedApkFile = null,
                    snackbar = "安装包校验失败，已删除，请重新下载",
                )
            }
            return
        }
        if (!ApkVerifier.canInstallPackages(container.appContext)) {
            _ui.update {
                it.copy(
                    showApkExistsPrompt = false,
                    cachedApkFile = null,
                    snackbar = "请先允许「观隅」安装未知应用",
                )
            }
            runCatching {
                container.appContext.startActivity(
                    ApkVerifier.unknownSourcesSettingsIntent(container.appContext)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        val uri = FileProvider.getUriForFile(container.appContext, "${container.appContext.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        container.appContext.startActivity(intent)
        _ui.update { it.copy(showApkExistsPrompt = false, cachedApkFile = null) }
    }

    fun forceRedownloadApk() {
        _ui.update { it.copy(showApkExistsPrompt = false, cachedApkFile = null) }
        downloadApk(force = true)
    }

    fun dismissApkExistsPrompt() {
        _ui.update { it.copy(showApkExistsPrompt = false, cachedApkFile = null) }
    }

    private fun resolveSourceUrl(template: String, assetUrl: String): String {
        return template.replace("{url}", assetUrl).trim()
    }

    fun checkForUpdate(silent: Boolean = false) {
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            _ui.update { it.copy(updateChecking = true, updateMessage = if (silent) null else "正在检查更新…") }
            val result = withContext(Dispatchers.IO) {
                container.updateChecker.checkLatest()
            }
            result.fold(
                onSuccess = { info ->
                    val current = VersionLogic.normalize(_ui.value.appVersionName)
                    val latest = VersionLogic.normalize(info.tagName)
                    val newer = VersionLogic.compare(latest, current) > 0
                    val matching = UpdateChecker.pickAssetForDevice(info.assets)
                    val msg = if (newer) {
                        "发现新版本 ${info.tagName}"
                    } else {
                        "已是最新版本（${_ui.value.appVersionName}）"
                    }
                    _ui.update {
                        it.copy(
                            updateChecking = false,
                            updateAvailable = newer,
                            latestVersionTag = info.tagName,
                            latestReleaseUrl = info.htmlUrl,
                            latestReleaseBody = info.body,
                            updateMessage = msg,
                            releaseAssets = info.assets,
                            matchingAsset = matching,
                            showHomeUpdate = silent && newer,
                            snackbar = if (silent) null else msg,
                        )
                    }
                },
                onFailure = { e ->
                    val msg = "检查更新失败：${e.message ?: "网络错误"}"
                    _ui.update {
                        it.copy(
                            updateChecking = false,
                            updateMessage = if (silent) it.updateMessage else msg,
                            snackbar = if (silent) null else msg,
                        )
                    }
                },
            )
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }

    companion object {
        private const val HITOKOTO_INTERVAL_MS = 30_000L
        const val PROBE_TIMEOUT_MS = 10_000L
        const val WEB_HOME_URL = "https://fanqie-dl.feixiaoqiu.top/"
    }
}
