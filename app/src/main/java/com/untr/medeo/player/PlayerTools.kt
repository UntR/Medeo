package com.untr.medeo.player

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.untr.medeo.data.local.SkipTimes
import com.untr.medeo.ui.components.MedeoTextButton
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.extra.SuperSwitch
import kotlin.math.roundToInt

private enum class Tool(val label: String) {
    Home("播放工具"), Lines("播放线路"), Timer("定时关闭"), Skip("跳过片头片尾"),
    Picture("画面与清晰度"), Enhancement("画质增强"), Gestures("手势设置"), Sound("音轨与字幕"), Marks("本集书签"),
    Speed("播放速度"), Monitor("播放监控")
}

@Composable
private fun Steps(title: String, value: Int, range: IntRange, step: Int, unit: String, change: (Int) -> Unit) {
    var draft by remember(value) { mutableIntStateOf(value) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            MedeoTextButton({ change((value - step).coerceAtLeast(range.first)) }) { Text("−", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
            Text(if (unit == "x") formatSpeed(draft / 10f) else "$draft$unit", color = MaterialTheme.colorScheme.primary)
            MedeoTextButton({ change((value + step).coerceAtMost(range.last)) }) { Text("+", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
        }
        Slider(draft.toFloat(), { draft = (it / step).roundToInt() * step },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChangeFinished = { change(draft) })
    }
}

@Composable
private fun Choices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 3) {
        labels.forEachIndexed { index, label ->
            PlaybackChoice(label, selected == index, Modifier.weight(1f)) { onSelect(index) }
        }
    }
}

@UnstableApi
@Composable
internal fun PlayerTools(
    wide: Boolean, vm: PlayerViewModel, controls: PlaybackControls, player: Player, enhancement: VideoEnhancer,
    showKey: String, episodeKey: String, heights: List<Int>, speed: Float, onSelectSpeed: (Float) -> Unit,
    monitor: MonitorMode, onMonitor: (MonitorMode) -> Unit,
    onRoute: (PlayerRoute) -> Unit, onSeek: (Long) -> Unit, onResize: (Int) -> Unit,
    onTracks: (() -> Unit)?, onPip: (() -> Unit)?
) {
    var page by rememberSaveable { mutableStateOf(Tool.Home) }
    val pref = vm.preferences
    val skip = pref.skip[showKey] ?: SkipTimes()
    val bookmarks = pref.bookmarks[episodeKey].orEmpty()
    val colors = MaterialTheme.colorScheme
    fun close() { controls.tools = false }
    fun saveSkip(value: SkipTimes) {
        vm.updatePreferences(pref.copy(skip = pref.skip + (showKey to value)))
    }
    fun setTimer(value: SleepTimer) {
        controls.timer = value
        page = Tool.Home
    }
    fun setMarks(value: List<Long>) {
        vm.updatePreferences(pref.copy(bookmarks = if (value.isEmpty()) pref.bookmarks - episodeKey
            else pref.bookmarks + (episodeKey to value.distinct().sorted())))
    }
    BackHandler { if (page == Tool.Home) close() else page = Tool.Home }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .46f)).clickable { close() })
        Surface(
            modifier = if (wide) Modifier.align(Alignment.CenterEnd).width(386.dp).fillMaxHeight()
                else Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 650.dp).fillMaxHeight(.83f),
            color = colors.background,
            shape = if (wide) RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp)
                else RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (page != Tool.Home) MedeoTextButton({ page = Tool.Home }) { Text("返回", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                    Text(page.label, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
                    MedeoTextButton(::close) { Text("完成", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                }
                key(page) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        @Composable fun entry(tool: Tool, value: String) {
                            SuperArrow(tool.label, rightActions = {
                                Text(value, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }, onClick = { page = tool })
                        }
                        when (page) {
                            Tool.Home -> {
                                Card {
                                    entry(Tool.Speed, formatSpeed(speed))
                                    entry(Tool.Picture, resizeOptions.firstOrNull { it.mode == pref.resize }?.label ?: "适应")
                                    entry(Tool.Enhancement, enhancement.settings.label)
                                    entry(Tool.Lines, vm.uiState.detail(vm.detailIndex)?.item?.sourceName.orEmpty().take(10))
                                    entry(Tool.Sound, "${controls.audioDelayMs} ms")
                                    if (onPip != null) SuperArrow("进入画中画", onClick = { close(); onPip() })
                                }
                                Card {
                                    entry(Tool.Skip, if (skip == SkipTimes()) "关闭" else "${skip.intro}s / ${skip.outro}s")
                                    entry(Tool.Timer, timerLabel(controls.timer))
                                    entry(Tool.Marks, "${bookmarks.size} 个")
                                    SuperSwitch(pref.autoplay, { vm.updatePreferences(pref.copy(autoplay = it)) }, "自动连播")
                                    SuperSwitch(pref.smartSwitch, { vm.updatePreferences(pref.copy(smartSwitch = it)) }, "智能换源")
                                }
                                Card {
                                    entry(Tool.Gestures, "双击 ${pref.doubleTapSeconds} 秒")
                                    entry(Tool.Monitor, listOf("关闭", "完整", "精简")[monitor.ordinal])
                                }
                            }
                            Tool.Lines -> {
                                Hint("根据最近 20 次实际播放评分，至少需要 3 次记录。")
                                Card {
                                    vm.routes().sortedByDescending { it.score ?: 50 }.forEach { line ->
                                        val active = line.detail == vm.detailIndex && line.line == vm.playSourceIndex
                                        SuperArrow(line.label, summary = (if (active) "当前线路  ·  " else "") +
                                            (line.score?.let { "$it 分" } ?: "暂无评估") + "  ·  ${line.samples} 次",
                                            onClick = { close(); if (!active) onRoute(line) })
                                    }
                                }
                            }
                            Tool.Skip -> {
                                Hint("仅应用于本片。设为 0 秒可关闭，已保存的续播位置优先。")
                                Card {
                                    Steps("片头", skip.intro, 0..600, 1, "秒") { saveSkip(skip.copy(intro = it)) }
                                    SuperArrow("当前位置设为片头结束", onClick = {
                                        saveSkip(skip.copy(intro = (player.currentPosition / 1000).toInt().coerceIn(0, 600)))
                                    })
                                }
                                Card {
                                    Steps("片尾", skip.outro, 0..600, 1, "秒") { saveSkip(skip.copy(outro = it)) }
                                    if (player.duration > 0) SuperArrow("当前位置设为片尾开始", onClick = {
                                        saveSkip(skip.copy(outro = ((player.duration - player.currentPosition) / 1000).toInt().coerceIn(0, 600)))
                                    })
                                }
                            }
                            Tool.Timer -> {
                                var minutes by remember { mutableIntStateOf(30) }
                                var episodes by remember { mutableIntStateOf(2) }
                                fun after(m: Int) = setTimer(SleepTimer(deadline = SystemClock.elapsedRealtime() + m * 60_000L))
                                Card {
                                    Choices(listOf("15 分钟","30 分钟","45 分钟","60 分钟","播完本集","关闭"), -1) {
                                        when (it) {
                                            4 -> setTimer(SleepTimer(episodes = 1))
                                            5 -> setTimer(SleepTimer())
                                            else -> after((it + 1) * 15)
                                        }
                                    }
                                }
                                Card {
                                    Steps("自定义", minutes, 1..180, 1, "分钟") { minutes = it }
                                    SuperArrow("开始 $minutes 分钟计时", onClick = { after(minutes) })
                                    Steps("含本集", episodes, 1..20, 1, "集") { episodes = it }
                                    SuperArrow("播完 $episodes 集停止", onClick = { setTimer(SleepTimer(episodes = episodes)) })
                                }
                            }
                            Tool.Picture -> {
                                Hint("画面比例")
                                Card { Choices(resizeOptions.map { it.label }, resizeOptions.indexOfFirst { it.mode == pref.resize }) {
                                    onResize(resizeOptions[it].mode)
                                } }
                                Hint(if (heights.size > 1) "清晰度 · 仅当前线路" else "当前片源没有多档清晰度")
                                Card { Choices(listOf("自动") + heights.map { "${it}p" },
                                    heights.indexOf(controls.quality) + 1) { controls.quality = heights.getOrNull(it - 1) } }
                                if (onPip != null) Card {
                                    SuperSwitch(pref.autoPip, { vm.updatePreferences(pref.copy(autoPip = it)) },
                                        "自动画中画", summary = "播放时返回桌面自动进入")
                                }
                            }
                            Tool.Enhancement -> {
                                val options = enhancement.settings
                                Hint("${enhancement.profile.chip.label} GPU  ·  ${enhancement.status}")
                                Card {
                                    SuperSwitch(options.upscale, { enhancement.configure(options.copy(upscale = it, compare = false)) },
                                        "空间超分", summary = "放大低清画面，保留边缘和纹理")
                                    SuperSwitch(options.interpolate, { enhancement.configure(options.copy(interpolate = it)) },
                                        "运动补帧", summary = "实验性 · 24 / 25 / 30 帧视频补至两倍")
                                    if (options.upscale) SuperSwitch(options.compare,
                                        { enhancement.configure(options.copy(compare = it)) },
                                        "同帧对比", summary = "放大时，左侧普通缩放，右侧超分")
                                }
                                if (options.enabled) {
                                    Hint("处理档位")
                                    Card {
                                        Choices(EnhancementLevel.entries.map { it.label }, options.level.ordinal) {
                                            enhancement.configure(options.copy(level = EnhancementLevel.entries[it]))
                                        }
                                        SuperArrow("恢复原画", onClick = { enhancement.configure(EnhancementSettings()) })
                                    }
                                    if (enhancement.metrics.isNotEmpty()) Hint(enhancement.metrics)
                                    Hint("自动按芯片选档。效率档最高 1080p，质量档最高 1440p，运动估计更精细。")
                                }
                                Hint("仅本次播放有效。倍速或画中画时暂停增强，过热或持续掉帧会自动降档或关闭。")
                            }
                            Tool.Gestures -> Card {
                                Steps("双击跳转", pref.doubleTapSeconds, 5..60, 5, "秒") {
                                    vm.updatePreferences(pref.copy(doubleTapSeconds = it))
                                }
                                Steps("长按倍速", (pref.boost * 10).roundToInt(), 10..30, 1, "x") {
                                    vm.updatePreferences(pref.copy(boost = it / 10f))
                                }
                                SuperSwitch(pref.swipeSeek, { vm.updatePreferences(pref.copy(swipeSeek = it)) }, "横滑快进快退")
                                SuperSwitch(pref.verticalGestures, { vm.updatePreferences(pref.copy(verticalGestures = it)) }, "亮度与音量手势")
                                SuperSwitch(pref.pinch, { vm.updatePreferences(pref.copy(pinch = it)) }, "双指缩放")
                            }
                            Tool.Speed -> Card {
                                SpeedSlider(speed, onSelectSpeed, Modifier.padding(16.dp), fineTune = true)
                            }
                            Tool.Sound -> {
                                if (onTracks != null) Card { SuperArrow("选择音轨与字幕", onClick = { close(); onTracks() }) }
                                Card {
                                    Steps("音频延迟", controls.audioDelayMs, -1000..1000, 50, "ms") { controls.audioDelayMs = it }
                                    Hint("正值让声音相对画面延后，仅本次播放有效。")
                                    SuperArrow("恢复同步", onClick = { controls.audioDelayMs = 0 })
                                }
                                Card {
                                    Steps("字幕大小", pref.subtitleSize, 60..200, 5, "%") { vm.updatePreferences(pref.copy(subtitleSize = it)) }
                                    Steps("底部距离", pref.subtitleBottom, 0..40, 1, "%") { vm.updatePreferences(pref.copy(subtitleBottom = it)) }
                                    Choices(listOf("白色","黄色","青色"), pref.subtitleColor) {
                                        vm.updatePreferences(pref.copy(subtitleColor = it))
                                    }
                                }
                            }
                            Tool.Marks -> Card {
                                SuperArrow("添加当前位置", onClick = { setMarks(bookmarks + player.currentPosition.coerceAtLeast(0)) })
                                bookmarks.forEach { time ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(formatPlaybackTime(time), Modifier.weight(1f).clickable { close(); onSeek(time) }.padding(16.dp))
                                        MedeoTextButton({ setMarks(bookmarks - time) }) { Text("删除", color = colors.error) }
                                    }
                                }
                            }
                            Tool.Monitor -> Card {
                                Choices(listOf("关闭", "完整", "精简"), monitor.ordinal) {
                                    onMonitor(MonitorMode.entries[it]); close()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun timerLabel(timer: SleepTimer): String {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(timer) {
        while (now < timer.deadline) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    return when {
        timer.episodes > 0 -> "剩余 ${timer.episodes} 集"
        timer.deadline > 0 -> formatPlaybackTime((timer.deadline - now).coerceAtLeast(0))
        else -> "关闭"
    }
}
