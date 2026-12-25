package com.feixiaoqiu.fanqiedl.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.feixiaoqiu.fanqiedl.data.BatteryHelper
import com.feixiaoqiu.fanqiedl.data.ExportFormat
import com.feixiaoqiu.fanqiedl.ui.theme.Primary
import com.feixiaoqiu.fanqiedl.ui.theme.TextPrimary
import com.feixiaoqiu.fanqiedl.ui.theme.TextSecondary
import com.feixiaoqiu.fanqiedl.viewmodel.MainUiState

@Composable
fun BookDetailDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onRead: () -> Unit,
) {
    val book = state.selected ?: return
    val info = state.detail
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Column {
                Text("书籍简介", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(info?.title ?: book.title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                val author = info?.author ?: book.author
                if (author.isNotBlank()) {
                    Text("作者：$author", color = TextSecondary, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                }
                if (state.detailLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        color = Primary,
                    )
                } else {
                    val abstract = info?.abstract ?: book.description
                    if (abstract.isBlank()) {
                        Text("暂无简介", color = TextSecondary)
                    } else {
                        abstract.split(Regex("\n+")).forEach { para ->
                            if (para.isNotBlank()) {
                                Text(
                                    text = para.trim(),
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    style = TextStyle(
                                        textIndent = TextIndent(firstLine = 28.sp)
                                    ),
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                            }
                        }
                    }
                    if (state.detailError != null) {
                        Text("详情：${state.detailError}", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onRead) { Text("在线阅读", color = Primary) }
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.White),
                ) { Text("下载") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = TextSecondary) }
        },
    )
}

@Composable
fun DownloadOptionsDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
    onStartBackground: () -> Unit,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onResumeChange: (Boolean) -> Unit,
    onFormatChange: (ExportFormat) -> Unit,
    onConcurrencyChange: (Int) -> Unit,
    onRetriesChange: (Int) -> Unit,
) {
    val context = LocalContext.current
    var batteryIgnored by remember { mutableStateOf(BatteryHelper.isIgnoring(context)) }
    val batteryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        batteryIgnored = BatteryHelper.isIgnoring(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = { Text("下载选项", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(),
            ) {
                if (!batteryIgnored) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "后台下载建议关闭电池优化，否则可能被系统中断",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                batteryLauncher.launch(BatteryHelper.ignoreRequestIntent(context))
                            },
                        ) { Text("去设置", color = Primary, fontSize = 12.sp) }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text("导出格式", color = TextSecondary, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        SelectChip(
                            label = fmt.label,
                            selected = state.exportFormat == fmt,
                            onClick = { onFormatChange(fmt) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                ChoiceRow(
                    label = "同时下载章节数",
                    options = listOf(1, 3, 5, 8),
                    selected = state.downloadConcurrency,
                    onSelect = onConcurrencyChange,
                )
                Spacer(modifier = Modifier.height(8.dp))
                ChoiceRow(
                    label = "单章失败重试",
                    options = listOf(0, 1, 2, 3),
                    selected = state.downloadRetries,
                    onSelect = onRetriesChange,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("起始/结束章留空或 0 表示整本", color = TextSecondary, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.startChapter,
                    onValueChange = onStartChange,
                    label = { Text("起始章", color = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dialogFieldColors(),
                    textStyle = TextStyle(color = TextPrimary),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = state.endChapter,
                    onValueChange = onEndChange,
                    label = { Text("结束章", color = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dialogFieldColors(),
                    textStyle = TextStyle(color = TextPrimary),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = state.resume,
                        onCheckedChange = onResumeChange,
                        colors = CheckboxDefaults.colors(checkedColor = Primary),
                    )
                    Text("断点续传", color = TextPrimary)
                }
            }
        },
        confirmButton = {
            Row {
                OutlinedButton(
                    onClick = onStartBackground,
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        contentColor = Primary,
                    ),
                ) { Text("后台下载") }
                Spacer(modifier = Modifier.padding(start = 4.dp))
                Button(
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = Color.White),
                ) { Text("开始") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = TextSecondary) }
        },
    )
}

@Composable
private fun ChoiceRow(
    label: String,
    options: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Text(label, color = TextSecondary, fontSize = 12.sp)
    Spacer(modifier = Modifier.height(4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { n ->
            SelectChip(
                label = n.toString(),
                selected = n == selected,
                onClick = { onSelect(n) },
            )
        }
    }
}

/** 可选中芯片：选中状态用颜色过渡动画，避免生硬跳变 */
@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) Primary else Color.Transparent,
        animationSpec = tween(180),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else TextPrimary,
        animationSpec = tween(180),
        label = "chipFg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Primary else TextSecondary.copy(alpha = 0.35f),
        animationSpec = tween(180),
        label = "chipBorder",
    )
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = 13.sp)
    }
}

@Composable
private fun dialogFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = Primary,
    unfocusedBorderColor = TextSecondary.copy(alpha = 0.35f),
    cursorColor = Primary,
    focusedLabelColor = Primary,
    unfocusedLabelColor = TextSecondary,
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
)

@Composable
fun DownloadProgressDialog(
    state: MainUiState,
    onCancel: () -> Unit,
    onBackground: () -> Unit,
) {
    val p = state.downloadProgress ?: return
    AlertDialog(
        onDismissRequest = {},
        containerColor = Color.White,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = { Text("下载中", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text(p.message, color = TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (p.percent.coerceIn(0, 100)) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = Primary,
                )
                if (p.total > 0) {
                    Text("${p.current}/${p.total}", color = TextSecondary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onBackground) { Text("后台下载", color = Primary) }
                TextButton(onClick = onCancel) { Text("取消", color = Primary) }
            }
        },
    )
}

@Composable
fun DownloadResultDialog(
    state: MainUiState,
    onDismiss: () -> Unit,
) {
    val r = state.downloadResult ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = {
            Text(
                when (r.status) {
                    "done" -> "完成"
                    "partial" -> "部分完成"
                    else -> "结果"
                },
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column {
                Text(r.message, color = TextPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(r.displayPath, color = TextSecondary, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("好的", color = Primary) }
        },
    )
}
