package com.partytable.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PartyColors = lightColorScheme(
    primary = AweiPalette.Primary,
    onPrimary = AweiPalette.White,
    primaryContainer = AweiPalette.Lilac,
    onPrimaryContainer = AweiPalette.Ink,
    secondary = AweiPalette.PurpleText,
    onSecondary = AweiPalette.White,
    secondaryContainer = AweiPalette.Lilac,
    onSecondaryContainer = AweiPalette.Ink,
    tertiary = Color(0xFF4D762A),
    tertiaryContainer = AweiPalette.Lime,
    onTertiaryContainer = AweiPalette.Ink,
    background = AweiPalette.Paper,
    onBackground = AweiPalette.Ink,
    surface = AweiPalette.White,
    onSurface = AweiPalette.Ink,
    surfaceVariant = AweiPalette.Tint,
    onSurfaceVariant = AweiPalette.Muted,
    outline = Color(0xFF817892),
    outlineVariant = AweiPalette.Line,
)

private val PartyTypography = Typography(
    displaySmall = TextStyle(fontSize = 33.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black),
    headlineLarge = TextStyle(fontSize = 33.sp, lineHeight = 39.sp, fontWeight = FontWeight.Black),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black),
    headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold),
)

private enum class Game { Bluff, Words }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.BLACK),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.BLACK),
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(colorScheme = PartyColors, typography = PartyTypography) {
                PartyApp()
            }
        }
    }
}

@Composable
private fun PartyApp() {
    var activeGame by rememberSaveable { mutableStateOf<Game?>(null) }
    val goHome: () -> Unit = { activeGame = null }
    BackHandler(enabled = activeGame != null, onBack = goHome)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (activeGame == null) AweiPalette.White else AweiPalette.Paper,
    ) {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                when (activeGame) {
                    Game.Bluff -> BluffGame(onExit = goHome)
                    Game.Words -> WordGame(onExit = goHome)
                    null -> GameLobby(onSelect = { activeGame = it })
                }
            }
        }
    }
}

@Composable
private fun GameLobby(onSelect: (Game) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 19.dp, vertical = 19.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painterResource(R.drawable.awei_logo),
                contentDescription = null,
                modifier = Modifier.size(58.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("阿伟就出发", style = MaterialTheme.typography.displaySmall)
                Text("一部手机，围桌开局", style = MaterialTheme.typography.bodySmall, color = AweiPalette.Muted)
            }
        }
        LobbyCard(
            title = "瞎掰王",
            details = "3–20 人",
            description = "大家编说法，看谁能骗过大聪明。",
            color = AweiPalette.Yellow,
            art = AweiArt.Bluff,
            onClick = { onSelect(Game.Bluff) },
        )
        LobbyCard(
            title = "双队猜词",
            details = "每队 3–20 人",
            description = "一队猜词，一队答题。",
            color = AweiPalette.Lilac,
            art = AweiArt.Words,
            onClick = { onSelect(Game.Words) },
        )
        Row(
            modifier = Modifier.padding(start = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(Modifier.size(7.dp)) { drawCircle(Color(0xFF4D762A)) }
            Text("离线可玩 · 轮流传手机", style = MaterialTheme.typography.bodySmall, color = AweiPalette.Muted)
        }
    }
}

@Composable
private fun LobbyCard(
    title: String,
    details: String,
    description: String,
    color: Color,
    art: AweiArt,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = color,
        contentColor = AweiPalette.Ink,
        border = BorderStroke(1.dp, AweiPalette.Ink.copy(alpha = .08f)),
    ) {
        val showArt = LocalDensity.current.fontScale < 1.4f
        Box(Modifier.heightIn(min = 192.dp).fillMaxWidth()) {
            if (showArt) {
                AweiCardArt(
                    art, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 8.dp).size(122.dp),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(if (showArt) .78f else 1f).align(Alignment.CenterStart).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(shape = RoundedCornerShape(99.dp), color = AweiPalette.White.copy(alpha = .68f)) {
                    Text(details, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Text(title, style = MaterialTheme.typography.headlineMedium)
                Text(description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                Surface(
                    modifier = Modifier.padding(top = 7.dp).size(34.dp),
                    shape = CircleShape,
                    color = AweiPalette.Ink,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(16.dp)) {
                            val width = size.width
                            val y = size.height * .50f
                            val tip = Offset(width * .85f, y)
                            val stroke = 2.7.dp.toPx()
                            drawLine(Color.White, Offset(width * .14f, y), tip, stroke, StrokeCap.Round)
                            drawLine(Color.White, Offset(width * .52f, size.height * .18f), tip, stroke, StrokeCap.Round)
                            drawLine(Color.White, Offset(width * .52f, size.height * .82f), tip, stroke, StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}
