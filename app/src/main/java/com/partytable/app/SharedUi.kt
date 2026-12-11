package com.partytable.app

import android.view.ViewTreeObserver
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

internal object AweiPalette {
    val Ink = Color(0xFF201B38)
    val Muted = Color(0xFF5B556E)
    val Primary = Color(0xFF6940D7)
    val Yellow = Color(0xFFFFDB4D)
    val Lime = Color(0xFFE0F6BA)
    val Lilac = Color(0xFFEBE2FF)
    val Paper = Color(0xFFFAF9FD)
    val White = Color.White
    val Line = Color(0xFFE5E0ED)
    val Tint = Color(0xFFF4F0FC)
    val Sun = Color(0xFFFFF2AE)
    val PurpleText = Color(0xFF522BAB)
}

@Composable
fun GamePage(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    footer: (@Composable () -> Unit)? = null,
    onRules: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 11.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = "返回" },
            ) {
                Canvas(Modifier.size(22.dp)) {
                    val stroke = 2.dp.toPx()
                    val tip = Offset(size.width * .36f, size.height * .5f)
                    drawLine(AweiPalette.Ink, tip, Offset(size.width * .68f, size.height * .18f), stroke, StrokeCap.Round)
                    drawLine(AweiPalette.Ink, tip, Offset(size.width * .68f, size.height * .82f), stroke, StrokeCap.Round)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                if (subtitle != null) {
                    Text(subtitle, color = AweiPalette.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (onRules != null) {
                TextButton(onClick = onRules, contentPadding = PaddingValues(horizontal = 7.dp)) {
                    Text("玩法", color = AweiPalette.PurpleText, fontWeight = FontWeight.Bold)
                }
            }
        }
        HorizontalDivider(color = AweiPalette.Line)

        key(title, subtitle) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 17.dp, vertical = 17.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }

        if (footer != null) {
            HorizontalDivider(color = AweiPalette.Line)
            Column(
                Modifier.fillMaxWidth().background(AweiPalette.Paper)
                    .padding(start = 17.dp, end = 17.dp, top = 10.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                footer()
            }
        }
    }
}

@Composable
fun GamePanel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(19.dp),
        color = color,
        contentColor = AweiPalette.Ink,
        border = BorderStroke(1.dp, if (color == AweiPalette.White) AweiPalette.Line else AweiPalette.Ink.copy(alpha = .09f)),
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun GameAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
) {
    val actionModifier = modifier.fillMaxWidth().heightIn(min = 54.dp)
    val shape = RoundedCornerShape(16.dp)
    val padding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
    val labelStyle = MaterialTheme.typography.labelLarge
    if (secondary) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = actionModifier,
            shape = shape,
            border = BorderStroke(1.dp, if (enabled) Color(0xFFD8C9ED) else AweiPalette.Line),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = AweiPalette.White,
                contentColor = AweiPalette.PurpleText,
                disabledContainerColor = Color(0xFFF6F3FA),
                disabledContentColor = AweiPalette.Muted,
            ),
            contentPadding = padding,
        ) {
            Text(label, style = labelStyle, textAlign = TextAlign.Center)
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = actionModifier,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = Color(0xFFEEEBF4),
                disabledContentColor = AweiPalette.Muted,
            ),
            contentPadding = padding,
        ) {
            Text(label, style = labelStyle, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun HidePrivateContentOnLeave(onHide: () -> Unit) {
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val hide by rememberUpdatedState(onHide)
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) hide()
        }
        val tree = view.viewTreeObserver
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (!focused) hide()
        }
        lifecycle.addObserver(observer)
        tree.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            lifecycle.removeObserver(observer)
            if (tree.isAlive) tree.removeOnWindowFocusChangeListener(focusListener)
            else if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        }
    }
}

private enum class JudgeDialog { Confirm, Reveal }
private const val HoldMillis = 600

@Composable
fun JudgePeekPanel(
    details: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    handoffLabel: String = "请先接过手机",
) {
    var pressing by remember(details) { mutableStateOf(false) }
    var revealed by remember(details) { mutableStateOf(false) }
    var dialog by remember(details) { mutableStateOf<JudgeDialog?>(null) }
    val view = LocalView.current
    HidePrivateContentOnLeave {
        pressing = false
        revealed = false
    }
    LaunchedEffect(pressing) {
        if (pressing) {
            delay(HoldMillis.toLong())
            if (pressing && view.hasWindowFocus()) revealed = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (pressing) 1f else 0f,
        animationSpec = tween(if (pressing) HoldMillis else 0),
        label = "裁判查看进度",
    )
    val shape = RoundedCornerShape(15.dp)
    GamePanel(modifier) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("裁判专用", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(
                handoffLabel, modifier = Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold,
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 125.dp)
                .semantics {
                    role = Role.Button
                    if (!revealed) contentDescription = "按住查看裁判信息，松开遮住"
                    onClick(label = "点按后确认查看") {
                        dialog = JudgeDialog.Confirm
                        true
                    }
                }
                .pointerInput(details) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (!view.hasWindowFocus()) return@awaitEachGesture
                        down.consume()
                        pressing = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || change.isConsumed || !change.pressed ||
                                    change.position.x !in 0f..size.width.toFloat() ||
                                    change.position.y !in 0f..size.height.toFloat()
                                ) break
                            }
                        } finally {
                            pressing = false
                            revealed = false
                        }
                    }
                },
            color = Color(0xFFF0E9FF),
            shape = shape,
            border = BorderStroke(1.dp, Color(0xFFD9C7F2)),
        ) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 125.dp).clip(shape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.matchParentSize()) {
                    if (progress > 0f) drawRect(AweiPalette.Yellow, size = Size(size.width * progress, size.height))
                }
                if (revealed) {
                    JudgeDetails(details, Modifier.padding(13.dp))
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Canvas(Modifier.size(22.dp, 23.dp)) {
                            val pen = 2.dp.toPx()
                            drawArc(
                                AweiPalette.PurpleText, 180f, 180f, false,
                                topLeft = Offset(size.width * .26f, size.height * .06f),
                                size = Size(size.width * .48f, size.height * .56f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(pen),
                            )
                            drawRoundRect(
                                AweiPalette.PurpleText, topLeft = Offset(size.width * .1f, size.height * .38f),
                                size = Size(size.width * .8f, size.height * .53f), cornerRadius = CornerRadius(pen, pen),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(pen),
                            )
                        }
                        Text("按住查看身份", style = MaterialTheme.typography.titleMedium)
                        Text("松开就会遮住", style = MaterialTheme.typography.bodySmall, color = AweiPalette.Muted)
                    }
                }
            }
        }
        TextButton(
            onClick = { dialog = JudgeDialog.Confirm },
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            Text("改用点按查看", color = AweiPalette.PurpleText, fontWeight = FontWeight.Bold)
        }
    }

    val shownDialog = dialog
    if (shownDialog != null) {
        AlertDialog(
            onDismissRequest = { dialog = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
            title = { Text(if (shownDialog == JudgeDialog.Confirm) "裁判查看" else "本局裁判信息") },
            text = {
                HidePrivateContentOnLeave { dialog = null }
                if (shownDialog == JudgeDialog.Confirm) {
                    Text("请确认手机在裁判手里，其他人先别看屏幕。")
                } else {
                    JudgeDetails(details, Modifier.clip(RoundedCornerShape(12.dp)).background(AweiPalette.Sun).padding(12.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = if (shownDialog == JudgeDialog.Confirm) JudgeDialog.Reveal else null
                }) {
                    Text(if (shownDialog == JudgeDialog.Confirm) "我已接过手机，查看身份" else "收起裁判信息")
                }
            },
            dismissButton = if (shownDialog == JudgeDialog.Confirm) {
                { TextButton(onClick = { dialog = null }) { Text("返回") } }
            } else null,
        )
    }
}

@Composable
private fun JudgeDetails(details: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        details.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(.38f))
                Text(
                    value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.End, modifier = Modifier.weight(.62f),
                )
            }
        }
    }
}
