package com.feixiaoqiu.fanqiedl.ui

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feixiaoqiu.fanqiedl.data.BackgroundMode
import com.feixiaoqiu.fanqiedl.data.BackgroundScale
import com.feixiaoqiu.fanqiedl.data.BatteryHelper
import com.feixiaoqiu.fanqiedl.data.CustomBackground
import com.feixiaoqiu.fanqiedl.data.DefaultNodes
import com.feixiaoqiu.fanqiedl.data.DownloadHistoryEntry
import com.feixiaoqiu.fanqiedl.data.DownloadSource
import com.feixiaoqiu.fanqiedl.data.NodeConfig
import com.feixiaoqiu.fanqiedl.data.ReleaseAsset
import com.feixiaoqiu.fanqiedl.ui.theme.Accent
import com.feixiaoqiu.fanqiedl.ui.theme.BgBlack
import com.feixiaoqiu.fanqiedl.ui.GlassFill
import com.feixiaoqiu.fanqiedl.ui.theme.CardMuted
import com.feixiaoqiu.fanqiedl.ui.theme.GlassText
import com.feixiaoqiu.fanqiedl.ui.theme.GlassTextSecondary
import com.feixiaoqiu.fanqiedl.ui.theme.OnDark
import com.feixiaoqiu.fanqiedl.ui.theme.Primary
import com.feixiaoqiu.fanqiedl.ui.theme.TextPrimary
import com.feixiaoqiu.fanqiedl.ui.theme.TextSecondary
import com.feixiaoqiu.fanqiedl.viewmodel.MainUiState
import com.feixiaoqiu.fanqiedl.viewmodel.NodeProbeInfo
import com.feixiaoqiu.fanqiedl.viewmodel.NodeProbePhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onRemove: (String) -> Unit,
    onAdd: (String) -> Unit,
    onUpdate: (String, String) -> Unit,
    onRestore: () -> Unit,
    onProbeAll: () -> Unit,
    onHitokotoUrlChange: (String) -> Unit,
    onSaveHitokoto: () -> Unit,
    onTestHitokoto: () -> Unit,
    onBgModeChange: (BackgroundMode) -> Unit,
    onBgApiChange: (String) -> Unit,
    onSaveBackground: () -> Unit,
    onRefreshBackground: () -> Unit,
    onAddCustomBg: (String, String) -> Unit = { _, _ -> },
    onRemoveCustomBg: (String) -> Unit = {},
    onUpdateCustomBg: (String, String, String) -> Unit = { _, _, _ -> },
    onSelectCustomBg: (String) -> Unit = {},
    onMoveCustomBg: (String, Int) -> Unit = { _, _ -> },
    onCheckUpdate: () -> Unit = {},
    onOpenRepo: () -> Unit = {},
    r18Accepted: Boolean = false,
    onAcceptR18: () -> Unit = {},
    onAddDownloadSource: (String, String) -> Unit = { _, _ -> },
    onRemoveDownloadSource: (String) -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onBackgroundScaleChange: (BackgroundScale) -> Unit = {},
    onBackgroundBlurChange: (Float) -> Unit = {},
    onResetMirrors: () -> Unit = {},
    onToggleAutoUpdateCheck: () -> Unit = {},
    onRemoveDownloadHistory: (String) -> Unit = {},
    onClearDownloadHistory: () -> Unit = {},
    onToggleAutoParseClipboard: () -> Unit = {},
) {
    var newUrl by remember { mutableStateOf("") }
    var showR18Dialog by remember { mutableStateOf(false) }
    var showAddDownloadSource by remember { mutableStateOf(false) }
    var showHiddenFeatureQuery by remember { mutableStateOf(false) }
    var showHiddenAlreadyEnabled by remember { mutableStateOf(false) }
    var toastTick by remember { mutableIntStateOf(0) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var historyExpanded by remember { mutableStateOf(false) }
    // 待确认删除的记录 id；"__all__" 表示清空全部
    var pendingHistoryDelete by remember { mutableStateOf<String?>(null) }

    // 进入设置时自动测速（已有结果就不重复打节点）
    LaunchedEffect(Unit) {
        if (state.nodeProbes.isEmpty()) onProbeAll()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
                }
                Text("设置", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionCard(title = "背景") {
                    // 第1行：缩放（同时作用于接口和本地）
                    Text("缩放：", color = GlassTextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        BackgroundScale.entries.forEach { scale ->
                            Row(
                                modifier = Modifier
                                    .selectable(
                                        selected = state.backgroundScale == scale,
                                        onClick = { onBackgroundScaleChange(scale) },
                                        role = Role.RadioButton,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = state.backgroundScale == scale,
                                    onClick = null,
                                    colors = RadioButtonDefaults.colors(selectedColor = Primary),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(scale.label, color = GlassText, fontSize = 13.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    // 分割线
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    // 接口背景区域（默认折叠，只显示启用的图源）
                    var bgListExpanded by remember { mutableStateOf(false) }
                    val activeTitle: String
                    val activeSubtitle: String
                    when {
                        state.backgroundMode == BackgroundMode.DEFAULT -> {
                            activeTitle = "栗次元图床"
                            activeSubtitle = DefaultNodes.DEFAULT_BACKGROUND_API
                        }
                        state.backgroundMode == BackgroundMode.R18 -> {
                            activeTitle = "妖狐R18（慎用）"
                            activeSubtitle = DefaultNodes.R18_BACKGROUND_API
                        }
                        state.backgroundMode == BackgroundMode.CUSTOM_API -> {
                            val cbg = state.customBackgrounds.find { it.id == state.selectedCustomBgId }
                            activeTitle = cbg?.name?.ifBlank { "自定义接口" } ?: "自定义接口"
                            activeSubtitle = cbg?.url?.ifBlank { "未设置" } ?: "未设置"
                        }
                        else -> {
                            activeTitle = "栗次元图床"
                            activeSubtitle = DefaultNodes.DEFAULT_BACKGROUND_API
                        }
                    }
                    Column(Modifier.selectableGroup()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { bgListExpanded = !bgListExpanded }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    activeTitle,
                                    color = if (state.backgroundMode == BackgroundMode.CUSTOM_API) Primary else Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    activeSubtitle,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = if (bgListExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (bgListExpanded) "收起" else "展开",
                                tint = TextSecondary,
                            )
                        }
                        if (bgListExpanded) {
                            BgOption(
                                selected = state.backgroundMode == BackgroundMode.DEFAULT,
                                title = "栗次元图床",
                                subtitle = DefaultNodes.DEFAULT_BACKGROUND_API,
                                onClick = { onBgModeChange(BackgroundMode.DEFAULT) },
                            )
                            if (state.r18HiddenEnabled) {
                                BgOption(
                                    selected = state.backgroundMode == BackgroundMode.R18,
                                    title = "妖狐R18（慎用）",
                                    subtitle = DefaultNodes.R18_BACKGROUND_API,
                                    onClick = {
                                        if (state.r18Accepted) {
                                            onBgModeChange(BackgroundMode.R18)
                                        } else {
                                            showR18Dialog = true
                                        }
                                    },
                                )
                            }
                            state.customBackgrounds.forEach { cbg ->
                                key(cbg.id) {
                                    CustomBgRow(
                                        cbg = cbg,
                                        selected = state.backgroundMode == BackgroundMode.CUSTOM_API &&
                                            state.selectedCustomBgId == cbg.id,
                                        onSelect = { onSelectCustomBg(cbg.id) },
                                        onUpdate = { name, url -> onUpdateCustomBg(cbg.id, name, url) },
                                        onRemove = { onRemoveCustomBg(cbg.id) },
                                        onMove = { delta -> onMoveCustomBg(cbg.id, delta) },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = false,
                                        onClick = { onAddCustomBg("", "") },
                                        role = Role.Button,
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("＋ 新增接口", color = Primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onRefreshBackground) {
                            Text("换一张", color = Primary)
                        }
                    }
                    if (state.backgroundScale == BackgroundScale.CROP) {
                        Spacer(modifier = Modifier.height(10.dp))
                        // 分割线
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.5.dp)
                                .background(Color.White.copy(alpha = 0.08f)),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("模糊：", color = GlassTextSecondary, fontSize = 12.sp)
                            Spacer(Modifier.width(8.dp))
                        Slider(
                            value = state.backgroundCropBlur.coerceIn(0f, 48f),
                            onValueChange = onBackgroundBlurChange,
                            valueRange = 0f..48f,
                            steps = 47,
                            colors = SliderDefaults.colors(
                                thumbColor = Primary,
                                activeTrackColor = Primary,
                                inactiveTrackColor = CardMuted,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${state.backgroundCropBlur.toInt()}dp",
                                color = GlassTextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.width(36.dp),
                            )
                        }
                    }
                }

                SectionCard(title = "一言") {
                    Field(
                        value = state.hitokotoUrl,
                        onValueChange = onHitokotoUrlChange,
                        label = "URL",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onSaveHitokoto, colors = primaryBtn()) { Text("保存") }
                        TextButton(onClick = onTestHitokoto) { Text("测试", color = Primary) }
                    }
                }

                SectionCard(title = "下载节点") {
                    Text(
                        "尽量填写番茄小说相关 API 节点；其他小说软件的接口不保证可用。",
                        color = GlassTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "如何找 API：打开必应 www.bing.com，搜索「番茄API状态」。若某条结果的网页标题与「番茄API状态」六字完全一致，复制该页 URL，在下方直接添加即可。",
                        color = GlassTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    state.nodes.forEachIndexed { idx, node ->
                        // key 必须带上：否则删除一条后，下一行会继承上一行的"已滑开"状态，连点删除会连锁误删
                        key(node.id) {
                            NodeRow(
                                node = node,
                                probeInfo = state.nodeProbes[node.id],
                                onUpdate = { url -> onUpdate(node.id, url) },
                                onRemove = { onRemove(node.id) },
                            )
                            if (idx < state.nodes.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp)
                                        .height(0.5.dp)
                                        .background(Color.White.copy(alpha = 0.08f)),
                                )
                            }
                        }
                    }
                    }
                    if (state.probeMessage != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(state.probeMessage, color = GlassTextSecondary, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onProbeAll,
                            enabled = !state.probingAll,
                            colors = primaryBtn(),
                        ) {
                            if (state.probingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (state.probingAll) "测速中…" else "一键测速")
                        }
                        TextButton(onClick = onRestore) { Text("恢复默认", color = Primary) }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Field(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        label = "http(s)://…",
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onAdd(newUrl)
                            newUrl = ""
                        },
                        colors = primaryBtn(),
                    ) { Text("添加") }
                }

                val context = LocalContext.current
                var isIgnoring by remember { mutableStateOf(BatteryHelper.isIgnoring(context)) }
                val batteryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult(),
                ) {
                    isIgnoring = BatteryHelper.isIgnoring(context)
                }
                if (!isIgnoring) {
                    SectionCard(title = "省电设置") {
                        Text(
                            "建议关闭电池优化以免下载中断",
                            color = GlassTextSecondary,
                            fontSize = 12.sp,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                batteryLauncher.launch(BatteryHelper.ignoreRequestIntent(context))
                            },
                        ) {
                            Text(
                                "关闭电池优化",
                                color = Primary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }

                SectionCard(title = "下载记录") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "最近 ${state.downloadHistory.size} 条下载记录",
                                color = GlassText,
                                fontSize = 13.sp,
                            )
                            Text(
                                "查看历史导出文件与结果",
                                color = GlassTextSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        if (state.downloadHistory.isNotEmpty()) {
                            TextButton(onClick = { pendingHistoryDelete = "__all__" }) {
                                Text("清空", color = Primary, fontSize = 13.sp)
                            }
                        }
                        IconButton(onClick = { historyExpanded = !historyExpanded }) {
                            Icon(
                                if (historyExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (historyExpanded) "收起" else "展开",
                                tint = GlassText,
                            )
                        }
                    }
                    AnimatedVisibility(visible = historyExpanded) {
                        Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
                            if (state.downloadHistory.isEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("暂无下载记录", color = GlassTextSecondary, fontSize = 12.sp)
                            } else {
                                Spacer(modifier = Modifier.height(4.dp))
                                state.downloadHistory.forEach { entry ->
                                    DownloadHistoryRow(
                                        entry = entry,
                                        onDelete = { pendingHistoryDelete = entry.id },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.5.dp)
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("自动解析剪贴板书籍链接", color = GlassText, fontSize = 13.sp)
                            Text(
                                "打开应用时识别剪贴板里的番茄链接",
                                color = GlassTextSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = state.autoParseClipboard,
                            onCheckedChange = { onToggleAutoParseClipboard() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Primary,
                                checkedTrackColor = Primary.copy(alpha = 0.4f),
                            ),
                        )
                    }
                }

                SectionCard(title = "关于") {
                    Text("软件AI制作，作者不会编程", color = GlassText, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "当前版本：${state.appVersionName.ifBlank { "—" }}",
                        color = GlassText,
                        fontSize = 14.sp,
                        modifier = Modifier.clickable {
                            val now = System.currentTimeMillis()
                            if (now - lastTapTime > 1000L) versionTapCount = 0
                            lastTapTime = now
                            versionTapCount++
                            if (versionTapCount >= 10) {
                                if (state.r18HiddenEnabled) {
                                    showHiddenAlreadyEnabled = true
                                    toastTick++
                                } else {
                                    showHiddenFeatureQuery = true
                                }
                            }
                        },
                    )
                    if (state.updateMessage != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(state.updateMessage, color = GlassTextSecondary, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onCheckUpdate,
                            enabled = !state.updateChecking,
                            colors = primaryBtn(),
                        ) {
                            Text(if (state.updateChecking) "检查中…" else "检查更新")
                        }
                        TextButton(onClick = onOpenRepo) {
                            Text("打开仓库", color = Primary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("启动时自动检查更新", color = GlassText, fontSize = 13.sp)
                            Text("打开应用时静默检测新版本", color = GlassTextSecondary, fontSize = 11.sp)
                        }
                        Switch(
                            checked = state.autoUpdateCheck,
                            onCheckedChange = { onToggleAutoUpdateCheck() },
                            colors = SwitchDefaults.colors(checkedThumbColor = Primary, checkedTrackColor = Primary.copy(alpha = 0.4f)),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("下载源（下载时自动测速选最快）", color = GlassTextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    state.downloadSources.forEach { source ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                source.name,
                                color = GlassText,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (!source.builtin) {
                                TextButton(
                                    onClick = { onRemoveDownloadSource(source.id) },
                                ) {
                                    Text("删除", color = Primary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            showAddDownloadSource = true
                        }) {
                            Text("+ 添加自定义源", color = Primary, fontSize = 12.sp)
                        }
                        TextButton(onClick = onResetMirrors) {
                            Text("恢复默认镜像", color = Primary, fontSize = 12.sp)
                        }
                    }
                    if (showAddDownloadSource) {
                        Spacer(Modifier.height(4.dp))
                        var newSrcName by remember { mutableStateOf("") }
                        var newSrcTmpl by remember { mutableStateOf("") }
                        OutlinedTextField(
                            value = newSrcName,
                            onValueChange = { newSrcName = it },
                            label = { Text("名称", color = GlassTextSecondary) },
                            singleLine = true,
                            colors = fieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = newSrcTmpl,
                            onValueChange = { newSrcTmpl = it },
                            label = { Text("URL 模板（用 {url} 占位）", color = GlassTextSecondary) },
                            singleLine = true,
                            colors = fieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                if (newSrcTmpl.isNotBlank()) {
                                    onAddDownloadSource(newSrcName, newSrcTmpl)
                                    newSrcName = ""
                                    newSrcTmpl = ""
                                    showAddDownloadSource = false
                                }
                            }) { Text("保存", color = Primary, fontSize = 13.sp) }
                            TextButton(onClick = {
                                showAddDownloadSource = false
                            }) { Text("取消", color = TextSecondary, fontSize = 13.sp) }
                        }
                    }

                    if (state.updateAvailable && state.releaseAssets.isNotEmpty()) {
                        val asset = state.matchingAsset ?: state.releaseAssets.firstOrNull() ?: return@SectionCard
                        val assetNote = if (asset.abi.isEmpty()) "已匹配 universal" else "已匹配 ${asset.abi}"
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "新版 ${state.latestVersionTag.orEmpty()} / ${asset.name}",
                            color = GlassTextSecondary,
                            fontSize = 12.sp,
                        )
                        Text(assetNote, color = GlassTextSecondary, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))

                        if (state.updateDownloadMessage != null) {
                            Text(
                                state.updateDownloadMessage,
                                color = if (state.updateDownloading) Accent else GlassTextSecondary,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        if (state.updateDownloading) {
                            LinearProgressIndicator(
                                progress = { state.updateDownloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = Primary,
                                trackColor = CardMuted,
                            )
                            Spacer(Modifier.height(6.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onDownloadUpdate,
                                enabled = !state.updateDownloading,
                                colors = primaryBtn(),
                            ) {
                                Text(if (state.updateDownloading) "下载中…" else "下载新版本")
                            }
                        }
                    }
                }
            }
        }

        if (showHiddenFeatureQuery) {
            AlertDialog(
                onDismissRequest = { /* 必须点按钮关闭 */ },
                title = { Text("隐藏功能", color = Color.White, fontSize = 18.sp) },
                text = { Text("是否启用隐藏功能？", color = Color(0xFFBBBBBB), fontSize = 14.sp) },
                confirmButton = {
                    TextButton(onClick = {
                        showHiddenFeatureQuery = false
                        showR18Dialog = true
                    }) {
                        Text("是", color = Primary, fontSize = 14.sp)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showHiddenFeatureQuery = false }) {
                        Text("否", color = Color(0xFFBBBBBB), fontSize = 14.sp)
                    }
                },
                containerColor = Color(0xFF1E1E2E),
            )
        }

        if (showHiddenAlreadyEnabled) {
            LaunchedEffect(toastTick) {
                delay(1500)
                showHiddenAlreadyEnabled = false
            }
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xCC1E1E2E))
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                ) {
                    Text(
                        "你已经开启功能了啊，笨蛋~",
                        color = Color.White,
                        fontSize = 14.sp,
                    )
                }
            }
        }

    if (showR18Dialog) {
        R18DisclaimerDialog(
            onAccept = {
                showR18Dialog = false
                onAcceptR18()
                onBgModeChange(BackgroundMode.R18)
            },
            onDecline = { showR18Dialog = false },
        )
    }

    pendingHistoryDelete?.let { target ->
        val deleteAll = target == "__all__"
        AlertDialog(
            onDismissRequest = { pendingHistoryDelete = null },
            containerColor = Color.White,
            titleContentColor = TextPrimary,
            textContentColor = TextPrimary,
            title = {
                Text(
                    if (deleteAll) "清空下载记录" else "删除下载记录",
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    if (deleteAll) {
                        "确定要删除全部下载记录？已导出的文件不会被删除。"
                    } else {
                        "确定要删除这条下载记录？已导出的文件不会被删除。"
                    },
                    color = TextPrimary,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (deleteAll) onClearDownloadHistory() else onRemoveDownloadHistory(target)
                    pendingHistoryDelete = null
                }) { Text("删除", color = Primary, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingHistoryDelete = null }) {
                    Text("取消", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun R18DisclaimerDialog(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    var countdown by remember { mutableIntStateOf(5) }
    LaunchedEffect(Unit) {
        while (countdown > 0) {
            delay(1000)
            countdown--
        }
    }

    AlertDialog(
        onDismissRequest = {},
        title = {
            Text("是否启用内置隐藏R18图源", color = Color.White, fontSize = 18.sp)
        },
        text = {
            Text(
                "启用后将解锁隐藏 R18 图源，请确认您已年满 18 周岁并符合当地法律法规。",
                color = Color(0xFFBBBBBB),
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        },
        confirmButton = {
            // 右手边：高亮取消，吸引点击
            TextButton(onClick = onDecline) {
                Text("取消", color = Primary, fontSize = 14.sp)
            }
        },
        dismissButton = {
            // 左手边：灰色确定，5 秒后才能点
            TextButton(
                onClick = onAccept,
                enabled = countdown <= 0,
            ) {
                Text(
                    if (countdown > 0) "确定（${countdown}s）" else "确定",
                    color = if (countdown > 0) Color(0xFF777777) else Color(0xFFBBBBBB),
                    fontSize = 14.sp,
                )
            }
        },
        containerColor = Color(0xFF1E1E2E),
    )
}

@Composable
private fun DisclaimerItem(title: String, body: String) {
    Text(
        title,
        color = Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        body,
        color = Color(0xFFBBBBBB),
        fontSize = 12.sp,
        lineHeight = 18.sp,
    )
}

@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label, color = GlassTextSecondary) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder, color = GlassTextSecondary.copy(alpha = 0.6f)) }
        } else null,
        colors = fieldColors(),
        textStyle = androidx.compose.ui.text.TextStyle(color = GlassText, fontSize = 14.sp),
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = GlassText,
    unfocusedTextColor = GlassText,
    focusedBorderColor = Primary,
    unfocusedBorderColor = GlassTextSecondary.copy(alpha = 0.35f),
    cursorColor = Primary,
    focusedLabelColor = Primary,
    unfocusedLabelColor = GlassTextSecondary,
    focusedContainerColor = Color(0x18FFFFFF),
    unfocusedContainerColor = Color(0x18FFFFFF),
)

@Composable
private fun BgOption(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = Primary,
                unselectedColor = TextSecondary,
            ),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = GlassText, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, color = GlassTextSecondary, fontSize = 11.sp, maxLines = 2)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        corner = 16.dp,
        fill = GlassFill,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, color = GlassText, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun NodeRow(
    node: NodeConfig,
    probeInfo: NodeProbeInfo?,
    onUpdate: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var url by remember(node.id, node.baseUrl) { mutableStateOf(node.baseUrl) }
    var editing by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val actionWidth = 56.dp
    val actionWidthPx = with(density) { (actionWidth * 2).toPx() }

    // 拖动时直接跟手（snap），松手/点击后吸附到开或关（tween）
    val targetOffset = when {
        dragging -> dragOffset
        opened -> -actionWidthPx
        else -> 0f
    }
    val offsetX by animateFloatAsState(
        targetValue = targetOffset,
        animationSpec = if (dragging) snap() else tween(durationMillis = 160),
        label = "nodeRowOffset",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp)),
    ) {
        // 左滑操作层
        Row(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Transparent),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(actionWidth)
                    .fillMaxHeight()
                    .background(Accent)
                    .clickable {
                        editing = true
                        opened = false
                        dragOffset = 0f
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("编辑", color = Color.White, fontSize = 13.sp)
            }
            Box(
                modifier = Modifier
                    .width(actionWidth)
                    .fillMaxHeight()
                    .background(Primary)
                    .clickable { onRemove() },
                contentAlignment = Alignment.Center,
            ) {
                Text("删除", color = Color.White, fontSize = 13.sp)
            }
        }

        // 前景行（暗底 + 玻璃上层）：整体跟手左移，露出底层按钮
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.roundToInt(), 0) }
                .background(Color(0xFF12121A))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                .background(GlassFill)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        dragOffset = (dragOffset + delta).coerceIn(-actionWidthPx, 0f)
                    },
                    onDragStarted = {
                        dragOffset = if (opened) -actionWidthPx else 0f
                        dragging = true
                    },
                    onDragStopped = {
                        opened = dragOffset < -actionWidthPx / 2
                        dragging = false
                        if (!opened) dragOffset = 0f
                    },
                )
                .clickable {
                    // 已展开时点内容先收回，避免误触底下的删除
                    if (opened) {
                        opened = false
                        dragOffset = 0f
                    }
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            ) {
                ProbeDot(probeInfo)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = url,
                    color = GlassText,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(4.dp))
                ProbeLabel(probeInfo)
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "左滑操作",
                    tint = TextSecondary.copy(alpha = 0.3f),
                    modifier = Modifier.size(12.dp)
                        .offset { IntOffset(0, 0) },
                )
            }
            if (editing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 8.dp),
                ) {
                    BasicTextField(
                        value = url,
                        onValueChange = { url = it },
                        singleLine = true,
                        textStyle = TextStyle(color = GlassText, fontSize = 13.sp),
                        cursorBrush = SolidColor(Primary),
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        onUpdate(url)
                        editing = false
                    }) { Text("保存", color = Primary, fontSize = 13.sp) }
                    TextButton(onClick = { editing = false }) {
                        Text("取消", color = TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbeDot(info: NodeProbeInfo?) {
    val color = probeLatencyColor(info)
    Icon(
        Icons.Default.Circle,
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(8.dp),
    )
}

@Composable
private fun ProbeLabel(info: NodeProbeInfo?) {
    if (info == null) return
    val text = when (info.phase) {
        NodeProbePhase.Idle -> return
        NodeProbePhase.Probing -> "测活中…"
        NodeProbePhase.Ok -> formatLatencyLabel(info.latencyMs ?: return)
        NodeProbePhase.Timeout -> "超时"
        NodeProbePhase.Fail -> info.error ?: "失败"
    }
    val color = probeLatencyColor(info)
    Text(text, color = color, fontSize = 12.sp)
}

private fun formatLatencyLabel(ms: Long): String {
    return "${ms}ms"
}

private fun probeLatencyColor(info: NodeProbeInfo?): Color {
    if (info == null) return TextSecondary
    return when (info.phase) {
        NodeProbePhase.Idle -> TextSecondary
        NodeProbePhase.Probing -> Color(0xFF9E9E9E)
        NodeProbePhase.Ok -> {
            val ms = info.latencyMs ?: return TextSecondary
            when {
                ms <= 100 -> Color(0xFF2E7D32)
                ms <= 200 -> Color(0xFF66BB6A)
                ms <= 500 -> Color(0xFFFDD835)
                ms <= 1000 -> Color(0xFFFF9800)
                else -> Color(0xFFFF5722)
            }
        }
        NodeProbePhase.Timeout -> Color(0xFFD32F2F)
        NodeProbePhase.Fail -> Color(0xFFD32F2F)
    }
}

@Composable
private fun CustomBgRow(
    cbg: CustomBackground,
    selected: Boolean,
    onSelect: () -> Unit,
    onUpdate: (String, String) -> Unit,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit,
) {
    var editUrl by remember(cbg.id, cbg.url) { mutableStateOf(cbg.url) }
    var editName by remember(cbg.id, cbg.name) { mutableStateOf(cbg.name) }
    var editing by remember { mutableStateOf(false) }
    var showReorder by remember { mutableStateOf(false) }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { showReorder = !showReorder },
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                BgOption(
                    selected = selected,
                    title = editName.ifBlank { "自定义接口" },
                    subtitle = editUrl,
                    onClick = {
                        if (selected) editing = !editing
                        else onSelect()
                    },
                )
            }
            if (showReorder) {
                Row {
                    IconButton(onClick = { onMove(-1) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "上移",
                            modifier = Modifier.rotate(180f),
                            tint = TextSecondary,
                        )
                    }
                    IconButton(onClick = { onMove(1) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下移",
                            tint = TextSecondary,
                        )
                    }
                }
            }
        }
        if (editing) {
            Field(value = editName, onValueChange = { editName = it }, label = "名称")
            Spacer(Modifier.height(4.dp))
            Field(value = editUrl, onValueChange = { editUrl = it }, label = "API 地址")
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    onUpdate(editName, editUrl)
                    editing = false
                }) { Text("保存", color = Primary, fontSize = 13.sp) }
                TextButton(onClick = {
                    onRemove()
                    editing = false
                }) { Text("删除", color = Primary, fontSize = 13.sp) }
                TextButton(onClick = { editing = false }) {
                    Text("取消", color = TextSecondary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun DownloadHistoryRow(
    entry: DownloadHistoryEntry,
    onDelete: () -> Unit,
) {
    val timeText = remember(entry.timestamp) {
        if (entry.timestamp <= 0L) ""
        else java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(entry.timestamp))
    }
    val statusColor = when (entry.status) {
        "done" -> Primary
        "partial" -> Color(0xFFE6A23C)
        else -> GlassTextSecondary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.title,
                    color = GlassText,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    entry.format.label,
                    color = Primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Primary.copy(alpha = 0.14f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                buildString {
                    append(entry.message)
                    if (entry.done > 0 && entry.total > 0) append(" · ${entry.done}/${entry.total} 章")
                    if (timeText.isNotBlank()) append(" · $timeText")
                },
                color = statusColor,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.displayPath.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    entry.displayPath,
                    color = GlassTextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        TextButton(onClick = onDelete) {
            Text("删除", color = Primary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun primaryBtn() = ButtonDefaults.buttonColors(
    containerColor = Primary,
    contentColor = Color.White,
)
