@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.partytable.app

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.regex.Pattern
import kotlin.random.Random

internal enum class WordTeam {
    A, B;

    val label: String get() = "$name 队"
    val opposite: WordTeam get() = if (this == A) B else A
    fun person(seat: Int): String = "$label ${seat + 1} 号"
}

internal data class WordSettings(val a: Int = 3, val b: Int = 3, val guessing: WordTeam = WordTeam.A) {
    val answering: WordTeam get() = guessing.opposite
    operator fun get(team: WordTeam): Int = if (team == WordTeam.A) a else b
    fun adjusted(team: WordTeam, delta: Int): WordSettings = when (team) {
        WordTeam.A -> copy(a = (a + delta).coerceIn(3, 20))
        WordTeam.B -> copy(b = (b + delta).coerceIn(3, 20))
    }
    fun isValid(): Boolean = a in 3..20 && b in 3..20
}

internal object WordHintLength {
    private val grapheme = Pattern.compile("\\X")
    const val Max = 10

    fun count(value: String): Int {
        val matcher = grapheme.matcher(value)
        var count = 0
        while (matcher.find()) count++
        return count
    }

    fun limit(value: String): String {
        val matcher = grapheme.matcher(value)
        repeat(Max) { if (!matcher.find()) return value }
        return value.substring(0, matcher.end())
    }
}

internal data class WordEntry(val term: String, val hints: List<String>) {
    fun validationMessage(): String? = when {
        term.isBlank() || hints.size !in 1..3 || hints.any(String::isBlank) ->
            "写一个词条，再给 1–3 条范围提示。"
        hints.any { WordHintLength.count(it) > WordHintLength.Max } ->
            "每条提示最多 10 个字。"
        term in hints -> "有一条提示和答案一样，换个范围提示吧。"
        hints.distinct().size != hints.size -> "提示重复了，留一条即可。"
        else -> null
    }

    companion object {
        fun fromInput(term: String, hints: List<String>) =
            WordEntry(term.trim(), hints.map(String::trim).filter(String::isNotEmpty))
    }
}

internal enum class WordStage { ANSWER_CARDS, GUESS_CARDS, JUDGE, QUESTIONS, VOTE, RESULT }

internal data class WordRound(
    val settings: WordSettings,
    val entry: WordEntry,
    val spy: Int,
    val stage: WordStage = WordStage.ANSWER_CARDS,
    val seat: Int = 0,
    val questions: Int = 0,
    val votes: List<Int> = emptyList(),
) {
    val viewer: WordTeam get() = if (stage == WordStage.ANSWER_CARDS) settings.answering else settings.guessing
    val dealing: Boolean get() = stage == WordStage.ANSWER_CARDS || stage == WordStage.GUESS_CARDS
    val hitCount: Int get() = votes.count { it == spy }
    val currentSpy: Boolean get() = stage == WordStage.GUESS_CARDS && seat == spy

    fun cardTerm(): String? = when {
        stage == WordStage.ANSWER_CARDS || currentSpy -> entry.term
        else -> null
    }

    fun nextCard(): WordRound = when (stage) {
        WordStage.ANSWER_CARDS, WordStage.GUESS_CARDS -> {
            if (seat + 1 < settings[viewer]) copy(seat = seat + 1)
            else copy(stage = if (stage == WordStage.ANSWER_CARDS) WordStage.GUESS_CARDS else WordStage.JUDGE, seat = 0)
        }
        else -> this
    }

    fun startQuestions(): WordRound = if (stage == WordStage.JUDGE) copy(stage = WordStage.QUESTIONS) else this

    fun changeCount(delta: Int): WordRound {
        if (stage != WordStage.QUESTIONS) return this
        return copy(questions = (questions.toLong() + delta).coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
    }

    fun beginVote(): WordRound = if (stage == WordStage.QUESTIONS) copy(stage = WordStage.VOTE) else this

    fun castVote(target: Int): WordRound {
        if (stage != WordStage.VOTE || target !in 0 until settings[settings.guessing]) return this
        val updated = votes + target
        return copy(votes = updated, stage = if (updated.size == settings[settings.answering]) WordStage.RESULT else WordStage.VOTE)
    }

    fun isValid(): Boolean {
        if (!settings.isValid() || entry.validationMessage() != null || spy !in 0 until settings[settings.guessing] ||
            questions < 0 || votes.any { it !in 0 until settings[settings.guessing] }
        ) return false
        val totalVotes = settings[settings.answering]
        return when (stage) {
            WordStage.ANSWER_CARDS, WordStage.GUESS_CARDS -> seat in 0 until settings[viewer] && questions == 0 && votes.isEmpty()
            WordStage.JUDGE -> seat == 0 && questions == 0 && votes.isEmpty()
            WordStage.QUESTIONS -> seat == 0 && votes.isEmpty()
            WordStage.VOTE -> seat == 0 && votes.size < totalVotes
            WordStage.RESULT -> seat == 0 && votes.size == totalVotes
        }
    }

    companion object {
        fun start(settings: WordSettings, entry: WordEntry, random: Random = Random.Default): WordRound {
            require(settings.isValid() && entry.validationMessage() == null)
            return WordRound(settings, entry, random.nextInt(settings[settings.guessing]))
        }
    }
}

private class WordStore(private val context: Context) {
    private val preferences = context.getSharedPreferences("word_match", Context.MODE_PRIVATE)

    fun settings(): WordSettings = runCatching {
        val saved = preferences.getString("settings_v2", null)
            ?: preferences.getString("active", null)
            ?: return WordSettings()
        JSONObject(saved).settings().takeIf(WordSettings::isValid) ?: WordSettings()
    }.getOrDefault(WordSettings())

    fun round(): WordRound? = runCatching {
        val saved = JSONObject(preferences.getString("active", null) ?: return null)
        if (saved.getInt("version") != 2) return null
        WordRound(
            settings = saved.settings(),
            entry = saved.getJSONObject("entry").entry(),
            spy = saved.getInt("spy"),
            stage = WordStage.valueOf(saved.getString("stage")),
            seat = saved.getInt("seat"),
            questions = saved.getInt("questions"),
            votes = saved.getJSONArray("votes").items { getInt(it) },
        ).takeIf(WordRound::isValid)
    }.getOrNull()

    fun save(settings: WordSettings) {
        preferences.edit().putString("settings_v2", settings.encode().toString()).apply()
    }

    fun save(round: WordRound) {
        val result = round.settings.encode()
            .put("version", 2)
            .put("entry", JSONObject().put("term", round.entry.term).put("hints", JSONArray(round.entry.hints)))
            .put("spy", round.spy)
            .put("stage", round.stage.name)
            .put("seat", round.seat)
            .put("questions", round.questions)
            .put("votes", JSONArray(round.votes))
        preferences.edit().putString("active", result.toString()).apply()
    }

    fun library(): List<WordEntry> = runCatching {
        val raw = context.assets.open("guess_terms.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        JSONArray(raw).items { getJSONObject(it).entry() }
    }.getOrDefault(emptyList())

    private fun JSONObject.settings() = WordSettings(getInt("a"), getInt("b"), WordTeam.valueOf(optString("guessing", "A")))
    private fun WordSettings.encode() = JSONObject().put("a", a).put("b", b).put("guessing", guessing.name)
    private fun JSONObject.entry() = WordEntry(getString("term"), getJSONArray("hints").items { getString(it) })
    private fun <T> JSONArray.items(read: JSONArray.(Int) -> T): List<T> = List(length()) { read(it) }
}

private enum class WordPicker { SETUP, HANDOFF, LIBRARY, CUSTOM, REVIEW }

@Composable
fun WordGame(onExit: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val store = remember(context) { WordStore(context) }
    val library = remember(store) { store.library() }
    var saved by remember(store) { mutableStateOf(store.round()) }
    var config by remember(store) { mutableStateOf(store.settings()) }
    var playing by rememberSaveable { mutableStateOf(false) }
    var picker by remember { mutableStateOf(WordPicker.SETUP) }
    var selection by remember { mutableStateOf<WordEntry?>(null) }
    var customSelected by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(0) }
    var customTerm by remember { mutableStateOf("") }
    var customHints by remember { mutableStateOf(listOf("", "", "")) }
    var cardOpen by remember { mutableStateOf(false) }
    var ballotOpen by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf<Int?>(null) }
    var rules by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmReplace by remember { mutableStateOf(false) }
    val round = saved.takeIf { playing }

    fun resetPicker() {
        playing = false
        picker = WordPicker.HANDOFF
        selection = null
        customSelected = false
        customHints = listOf("", "", "")
        customTerm = ""
        query = ""
        page = 0
    }

    fun changeConfig(value: WordSettings) {
        config = value
        store.save(value)
    }

    fun choose(entry: WordEntry, custom: Boolean) {
        selection = entry
        customSelected = custom
        picker = WordPicker.REVIEW
    }

    fun randomize() {
        val entries = if (library.size > 1) library.filterNot { it == selection } else library
        entries.randomOrNull()?.let { choose(it, custom = false) }
    }

    fun update(next: WordRound) {
        cardOpen = false
        ballotOpen = false
        choice = null
        store.save(next)
        saved = next
        playing = true
    }

    fun back() {
        when {
            rules -> rules = false
            cardOpen -> cardOpen = false
            ballotOpen -> {
                ballotOpen = false
                choice = null
            }
            round?.stage == WordStage.RESULT -> {
                picker = WordPicker.SETUP
                playing = false
                onExit()
            }
            round != null -> confirmExit = true
            else -> when (picker) {
                WordPicker.SETUP -> onExit()
                WordPicker.HANDOFF -> picker = WordPicker.SETUP
                WordPicker.LIBRARY -> picker = WordPicker.HANDOFF
                WordPicker.CUSTOM -> picker = WordPicker.LIBRARY
                WordPicker.REVIEW -> picker = if (customSelected) WordPicker.CUSTOM else WordPicker.LIBRARY
            }
        }
    }

    val showRules = {
        cardOpen = false
        ballotOpen = false
        choice = null
        rules = true
    }

    BackHandler(onBack = ::back)
    HidePrivateContentOnLeave {
        cardOpen = false
        ballotOpen = false
        choice = null
        if (round == null && picker in setOf(WordPicker.LIBRARY, WordPicker.CUSTOM, WordPicker.REVIEW)) {
            picker = WordPicker.HANDOFF
        }
    }

    if (round == null) {
        when (picker) {
            WordPicker.SETUP -> WordSetupPage(config, saved, ::back, showRules, ::changeConfig, {
                if (saved?.stage?.let { it != WordStage.RESULT } == true) confirmReplace = true else resetPicker()
            }, {
                saved?.let {
                    changeConfig(it.settings)
                    playing = true
                }
            })
            WordPicker.HANDOFF -> GamePage(
                title = "双队猜词 · 选词",
                subtitle = "答题队先拿手机",
                onBack = ::back,
                onRules = showRules,
                footer = { GameAction("我已接过手机，打开词库", { picker = WordPicker.LIBRARY }) },
            ) {
                WordTeamStrip(config)
                WordHandoffCard("交给 ${config.answering.label}", "答题队负责选词。接过手机后打开词库。", config.answering)
            }
            WordPicker.LIBRARY -> key(page) {
                WordLibraryPage(
                    config.answering, library, query, page, ::back, showRules,
                    onQuery = {
                        query = it
                        page = 0
                    },
                    onPage = { page = it },
                    onRandom = ::randomize,
                    onCustom = { picker = WordPicker.CUSTOM },
                    onChoose = { choose(it, custom = false) },
                )
            }
            WordPicker.CUSTOM -> {
                val entry = WordEntry.fromInput(customTerm, customHints)
                WordCustomPage(
                    config.answering, customTerm, customHints, entry.validationMessage(), ::back, showRules,
                    onTerm = { customTerm = it },
                    onHint = { index, value ->
                        customHints = customHints.mapIndexed { i, old -> if (i == index) WordHintLength.limit(value) else old }
                    },
                    onReview = { choose(entry, custom = true) },
                )
            }
            WordPicker.REVIEW -> selection?.let { entry ->
                GamePage(
                    title = "确认本局词条",
                    subtitle = "${config.answering.label} · 答题队专用",
                    onBack = ::back,
                    onRules = showRules,
                    footer = { GameAction("确认用这个词，开始发牌", { if (!playing) update(WordRound.start(config, entry)) }) },
                ) {
                    GamePanel(color = config.answering.surface()) {
                        WordTag("真词条")
                        WordDisplay(entry.term)
                        WordHeading("公开范围提示")
                        WordTags(entry.hints)
                    }
                    GameAction(
                        if (customSelected) "修改词条或提示" else "再抽一个",
                        { if (customSelected) picker = WordPicker.CUSTOM else randomize() },
                        secondary = true,
                        enabled = customSelected || library.size > 1,
                    )
                    WordHint("确认后先由答题队按座位传看，再交给猜词队。")
                }
            }
        }
    } else {
        when (round.stage) {
            WordStage.ANSWER_CARDS, WordStage.GUESS_CARDS -> WordCardPage(
                round, cardOpen, ::back, showRules,
                onReveal = { if (saved == round && view.hasWindowFocus()) cardOpen = true },
                onNext = { if (cardOpen && saved == round) update(round.nextCard()) },
            )
            WordStage.JUDGE -> GamePage(
                title = "交给裁判",
                subtitle = "两队已看完牌",
                onBack = ::back,
                onRules = showRules,
                footer = { GameAction("开始公开计次", { if (saved == round) update(round.startQuestions()) }) },
            ) {
                JudgePeekPanel(
                    listOf("${round.settings.guessing.label}卧底" to round.settings.guessing.person(round.spy), "真词条" to round.entry.term),
                )
                GamePanel(color = AweiPalette.Tint) {
                    WordHeading("下一步开始提问")
                    WordHint("${round.settings.guessing.label}发问，${round.settings.answering.label}回答。裁判每听到一次提问就记一次。")
                }
            }
            WordStage.QUESTIONS -> WordCounterPage(
                round, ::back, showRules,
                onChange = { delta -> saved?.takeIf { it.stage == WordStage.QUESTIONS }?.let { update(it.changeCount(delta)) } },
                onVote = { saved?.takeIf { it.stage == WordStage.QUESTIONS }?.let { update(it.beginVote()) } },
            )
            WordStage.VOTE -> WordVotePage(
                round, ballotOpen, choice, ::back, showRules,
                onOpen = { if (saved == round && view.hasWindowFocus()) ballotOpen = true },
                onChoose = { if (saved == round && ballotOpen) choice = it },
                onSeal = {
                    val picked = choice
                    if (picked != null && ballotOpen && saved == round) update(round.castVote(picked))
                },
            )
            WordStage.RESULT -> WordResultPage(round, ::back, showRules) { swap ->
                val old = round.settings
                changeConfig(if (swap) old.copy(guessing = old.answering) else old)
                resetPicker()
            }
        }
    }

    if (rules) AlertDialog(
        onDismissRequest = { rules = false },
        title = { Text("双队猜词怎么玩") },
        text = {
            Text("答题队挑词并先看牌。猜词队看到同一组提示，其中随机一位卧底还能看真词条。两队看完后交给裁判。猜词队发问，答题队回答，裁判记提问次数。答题队逐人封票后揭晓卧底。")
        },
        confirmButton = { TextButton(onClick = { rules = false }) { Text("知道了") } },
    )
    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text("先回设置？") },
        text = { Text("已发的牌、提问次数和已封的票会保留，下次可以继续。") },
        confirmButton = {
            TextButton(onClick = {
                confirmExit = false
                picker = WordPicker.SETUP
                playing = false
            }) { Text("保存并返回") }
        },
        dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("继续玩") } },
    )
    if (confirmReplace) AlertDialog(
        onDismissRequest = { confirmReplace = false },
        title = { Text("开始新一局？") },
        text = { Text("发出新一局的牌后，会替换当前保存的进度。") },
        confirmButton = { TextButton(onClick = { confirmReplace = false; resetPicker() }) { Text("开始新局") } },
        dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("取消") } },
    )
}

@Composable
private fun WordSetupPage(
    config: WordSettings,
    saved: WordRound?,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onChange: (WordSettings) -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit,
) {
    GamePage(
        title = "双队猜词",
        subtitle = "一队猜词，一队回答。",
        onBack = onBack,
        onRules = onRules,
        footer = { GameAction("把手机交给 ${config.answering.label}选词", onStart) },
    ) {
        saved?.let {
            GamePanel {
                WordHeading(if (it.stage == WordStage.RESULT) "上局已揭晓" else "上局已保存")
                WordHint("${it.settings.guessing.label} 猜词 · ${it.settings.answering.label} 回答")
                GameAction(if (it.stage == WordStage.RESULT) "查看上局" else "继续上局", onResume, secondary = true)
            }
        }
        GamePanel {
            WordHeading("哪一队先猜词？")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                WordTeam.entries.forEach { team ->
                    WordChoice("${team.label} 猜词", config.guessing == team, { onChange(config.copy(guessing = team)) }, Modifier.weight(1f))
                }
            }
            WordHint("答题队先选词，猜词队随机产生 1 位卧底。")
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 340.dp || LocalDensity.current.fontScale >= 1.4f) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    WordTeam.entries.forEach { team ->
                        WordTeamCount(team, config[team]) { onChange(config.adjusted(team, it)) }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    WordTeam.entries.forEach { team ->
                        WordTeamCount(team, config[team], Modifier.weight(1f)) { onChange(config.adjusted(team, it)) }
                    }
                }
            }
        }
        GamePanel(color = AweiPalette.Tint) {
            WordHeading("这一局怎么玩")
            WordHint("答题队先看词，猜词队再看牌。由裁判计提问次数，最后答题队投票找卧底。")
        }
    }
}

@Composable
private fun WordTeamCount(team: WordTeam, count: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    GamePanel(modifier, color = team.surface()) {
        WordHeading("${team.label}人数", Modifier.fillMaxWidth(), TextAlign.Center)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            WordStepper("−", "${team.label}减少一人", count > 3, { onChange(-1) })
            Text(
                count.toString(), modifier = Modifier.widthIn(min = 29.dp).padding(horizontal = 4.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            )
            WordStepper("+", "${team.label}增加一人", count < 20, { onChange(1) })
        }
    }
}

@Composable
private fun WordStepper(symbol: String, label: String, available: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = available, shape = RoundedCornerShape(13.dp),
        color = if (available) AweiPalette.White else AweiPalette.Tint,
        border = BorderStroke(1.dp, AweiPalette.Line),
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(symbol, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (available) AweiPalette.PurpleText else AweiPalette.Muted)
        }
    }
}

@Composable
private fun WordLibraryPage(
    answering: WordTeam,
    library: List<WordEntry>,
    query: String,
    page: Int,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onQuery: (String) -> Unit,
    onPage: (Int) -> Unit,
    onRandom: () -> Unit,
    onCustom: () -> Unit,
    onChoose: (WordEntry) -> Unit,
) {
    val found = remember(query, library) {
        val pieces = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        if (pieces.isEmpty()) library else library.filter { entry ->
            val index = entry.term + " " + entry.hints.joinToString(" ")
            pieces.all { index.contains(it, ignoreCase = true) }
        }
    }
    val size = 8
    val pageCount = ((found.size + size - 1) / size).coerceAtLeast(1)
    val current = page.coerceIn(0, pageCount - 1)
    GamePage(title = "${answering.label}选词", subtitle = "答题队专用", onBack = onBack, onRules = onRules) {
        GamePanel(color = answering.surface()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                WordHeading("从词库选一个", Modifier.weight(1f))
                WordTag("${library.size} 个词条")
            }
            WordInput(
                query, onQuery, "搜索词语或范围，如 人物", ImeAction.Search,
                description = "搜索词语或范围", search = true,
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 250.dp || LocalDensity.current.fontScale >= 1.4f) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        GameAction("随机抽一个", onRandom, enabled = library.isNotEmpty())
                        GameAction("手输词条", onCustom, secondary = true)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        GameAction("随机抽一个", onRandom, Modifier.weight(1f), enabled = library.isNotEmpty())
                        GameAction("手输词条", onCustom, Modifier.weight(1f), secondary = true)
                    }
                }
            }
        }
        if (found.isEmpty()) {
            GamePanel(color = AweiPalette.Tint) {
                WordHeading("没找到词条")
                WordHint("试试换个关键词，或由答题队手输词条。")
            }
        } else {
            if (query.isNotBlank()) WordHint("找到 ${found.size} 个词条")
            val entries = found.subList(current * size, minOf((current + 1) * size, found.size))
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                color = AweiPalette.White, border = BorderStroke(1.dp, AweiPalette.Line),
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 3.dp)) {
                    entries.forEachIndexed { index, entry ->
                        Surface(onClick = { onChoose(entry) }, color = AweiPalette.White) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 53.dp).padding(4.dp, 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    WordHeading(entry.term)
                                    WordHint(entry.hints.joinToString(" · "))
                                }
                                Text("›", fontSize = 24.sp, color = AweiPalette.Primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (index != entries.lastIndex) HorizontalDivider(color = AweiPalette.Line)
                    }
                }
            }
            if (pageCount > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameAction("上一页", { onPage(current - 1) }, Modifier.weight(1f), enabled = current > 0, secondary = true)
                    WordHint("${current + 1} / $pageCount")
                    GameAction("下一页", { onPage(current + 1) }, Modifier.weight(1f), enabled = current + 1 < pageCount, secondary = true)
                }
            }
        }
    }
}

@Composable
private fun WordCustomPage(
    team: WordTeam,
    term: String,
    hints: List<String>,
    issue: String?,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onTerm: (String) -> Unit,
    onHint: (Int, String) -> Unit,
    onReview: () -> Unit,
) {
    GamePage(
        title = "手输词条",
        subtitle = "${team.label} · 答题队专用",
        onBack = onBack,
        onRules = onRules,
        footer = { GameAction("检查词条和提示", onReview, enabled = issue == null) },
    ) {
        GamePanel {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                WordHeading("真正词条")
                WordInput(term, onTerm, "输入本局答案", ImeAction.Next, description = "真正词条")
            }
        }
        GamePanel {
            WordHeading("初始化范围提示")
            WordHint("双方看到同一组提示。填 1–3 条，每条最多 10 个字。")
            hints.forEachIndexed { index, value ->
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WordHeading("提示 ${index + 1}")
                            if (index > 0) WordHint("选填")
                        }
                        WordHint("${WordHintLength.count(value)} / 10")
                    }
                    WordInput(
                        value, { onHint(index, it) }, listOf("例如 物品", "例如 户外用品", "例如 休闲娱乐")[index],
                        if (index == hints.lastIndex) ImeAction.Done else ImeAction.Next,
                        description = "提示 ${index + 1}",
                    )
                }
            }
            if (issue != null) WordHint(issue, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun WordCardPage(
    round: WordRound,
    open: Boolean,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onReveal: () -> Unit,
    onNext: () -> Unit,
) {
    val team = round.viewer
    val answering = round.stage == WordStage.ANSWER_CARDS
    val isLast = round.seat + 1 == round.settings[team]
    GamePage(
        title = "${team.label}看牌",
        subtitle = "${if (answering) "答题队" else "猜词队"} · 第 ${round.seat + 1} / ${round.settings[team]} 位",
        onBack = onBack,
        onRules = onRules,
        footer = {
            if (!open) GameAction("我已接过手机，查看牌", onReveal)
            else GameAction(
                when {
                    !isLast -> "收牌，交给下一位"
                    answering -> "收牌，交给猜词队"
                    else -> "收牌，交给裁判"
                },
                onNext,
            )
        },
    ) {
        WordTeamStrip(round.settings)
        if (open) {
            GamePanel(color = team.surface()) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 219.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    WordTag(if (answering) "答题队" else if (round.currentSpy) "猜词队 · 卧底" else "猜词队 · 猜词者")
                    round.cardTerm()?.let { term ->
                        WordHeading("真词条")
                        WordDisplay(term)
                    }
                    WordHeading("公开范围提示")
                    WordTags(round.entry.hints)
                    WordHint(
                        when {
                            answering -> "记住词条。提问开始后根据问题回答。"
                            round.currentSpy -> "跟队友一起提问，留意别让答题队发现你的身份。"
                            else -> "根据提示一起发问，试着猜出词条。"
                        },
                    )
                }
            }
        } else {
            if (!answering && round.seat == 0) {
                GamePanel(color = AweiPalette.Tint) { WordHint("答题队已看完，请把手机交给猜词队。") }
            }
            WordHandoffCard("交给 ${team.person(round.seat)}", "接过手机后再翻牌。", team)
        }
    }
}

@Composable
private fun WordCounterPage(
    round: WordRound,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onChange: (Int) -> Unit,
    onVote: () -> Unit,
) {
    GamePage(
        title = "提问计次",
        subtitle = "${round.settings.guessing.label} 提问 · ${round.settings.answering.label} 回答",
        onBack = onBack,
        onRules = onRules,
        footer = { GameAction("提问结束，${round.settings.answering.label}投票", onVote, secondary = true) },
    ) {
        WordTeamStrip(round.settings)
        GamePanel(color = AweiPalette.Tint) {
            WordHeading("公开范围提示")
            WordTags(round.entry.hints)
        }
        GamePanel {
            WordHeading("提问次数", Modifier.fillMaxWidth(), TextAlign.Center)
            Text(
                round.questions.toString(),
                Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                textAlign = TextAlign.Center, style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Black, color = AweiPalette.Ink,
            )
            GameAction("＋ 记一次提问", { onChange(1) })
            GameAction("撤回一次", { onChange(-1) }, enabled = round.questions > 0, secondary = true)
        }
    }
}

@Composable
private fun WordVotePage(
    round: WordRound,
    open: Boolean,
    choice: Int?,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onOpen: () -> Unit,
    onChoose: (Int) -> Unit,
    onSeal: () -> Unit,
) {
    val answering = round.settings.answering
    val guessing = round.settings.guessing
    val total = round.settings[answering]
    val index = round.votes.size
    GamePage(
        title = "${answering.label}投票",
        subtitle = if (open) "${answering.person(index)} · 第 ${index + 1} / $total 票" else "已投 $index / $total 票",
        onBack = onBack,
        onRules = onRules,
        footer = {
            if (!open) GameAction("我已接过手机，开始投票", onOpen)
            else GameAction(
                if (index + 1 == total) "封最后一票，揭晓卧底" else "封票，交给下一位",
                onSeal,
                enabled = choice != null,
            )
        },
    ) {
        if (!open) {
            WordHandoffCard("交给 ${answering.person(index)}", "每人投一票，全队投完后揭晓。", answering)
        } else {
            GamePanel {
                WordHeading("谁是 ${guessing.label}的卧底？")
                val candidates = (0 until round.settings[guessing]).chunked(2)
                candidates.forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { candidate ->
                            WordChoice(guessing.person(candidate), choice == candidate, { onChoose(candidate) }, Modifier.weight(1f))
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
                WordHint("选一人后封票，已投结果会一起揭晓。")
            }
        }
    }
}

@Composable
private fun WordResultPage(round: WordRound, onBack: () -> Unit, onRules: () -> Unit, onReplay: (Boolean) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val guess = round.settings.guessing
    val answer = round.settings.answering
    GamePage(
        title = "双队猜词 · 揭晓", onBack = onBack, onRules = onRules,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GameAction("同队再开一轮", { onReplay(false) })
                GameAction("交换问答队再玩", { onReplay(true) }, secondary = true)
            }
        },
    ) {
        GamePanel(color = guess.surface()) {
            WordTag("卧底是")
            WordDisplay(guess.person(round.spy))
            WordHint("${answer.label}有 ${round.hitCount} / ${round.votes.size} 票投中。")
        }
        GamePanel(color = AweiPalette.Sun) {
            WordTag("真词条")
            WordDisplay(round.entry.term)
            WordTags(round.entry.hints)
        }
        GamePanel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                WordHeading("本局提问", Modifier.weight(1f))
                WordHeading("${round.questions} 次")
            }
        }
        GamePanel {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "收起各座位票数" else "查看各座位票数", color = AweiPalette.PurpleText)
            }
            if (expanded) {
                repeat(round.settings[guess]) { seat ->
                    HorizontalDivider(color = AweiPalette.Line)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        WordHint(guess.person(seat))
                        WordHeading("${round.votes.count { it == seat }} 票")
                    }
                }
            }
        }
    }
}

@Composable
private fun WordTeamStrip(settings: WordSettings) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf(settings.guessing to "猜词队 · 提问", settings.answering to "答题队 · 回答").forEach { (team, duty) ->
            Surface(
                modifier = Modifier.weight(1f), color = team.surface(), shape = RoundedCornerShape(13.dp),
                border = BorderStroke(1.dp, AweiPalette.Line),
            ) {
                Column(Modifier.padding(horizontal = 11.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    WordHeading(team.label)
                    WordHint(duty)
                }
            }
        }
    }
}

@Composable
private fun WordHandoffCard(title: String, explanation: String, team: WordTeam) {
    GamePanel(color = team.surface()) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 214.dp).padding(vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(color = AweiPalette.Yellow, shape = RoundedCornerShape(19.dp), border = BorderStroke(1.dp, AweiPalette.Line)) {
                Text("↗", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), fontSize = 38.sp,
                    fontWeight = FontWeight.Black, color = AweiPalette.Ink)
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, color = AweiPalette.Ink)
            WordHint(explanation)
        }
    }
}

@Composable
private fun WordTags(hints: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        hints.forEach { WordTag(it, roomy = true) }
    }
}

@Composable
private fun WordTag(text: String, roomy: Boolean = false) {
    Surface(
        color = AweiPalette.White.copy(alpha = 0.8f),
        shape = RoundedCornerShape(if (roomy) 10.dp else 20.dp),
        border = if (roomy) BorderStroke(1.dp, AweiPalette.Line) else null,
    ) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = if (roomy) 5.dp else 4.dp),
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = AweiPalette.Ink)
    }
}

@Composable
private fun WordChoice(label: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick, color = if (isSelected) AweiPalette.Lilac else AweiPalette.White,
        shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, if (isSelected) AweiPalette.Primary else AweiPalette.Line),
        modifier = modifier.heightIn(min = 48.dp).semantics { selected = isSelected },
    ) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            Text(if (isSelected) "$label ✓" else label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = AweiPalette.Ink)
        }
    }
}

@Composable
private fun WordInput(
    value: String, onValue: (String) -> Unit, placeholder: String, ime: ImeAction, description: String, search: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onValue, placeholder = { Text(placeholder, color = AweiPalette.Muted) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
        singleLine = true, shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(imeAction = ime, autoCorrectEnabled = false),
        leadingIcon = if (search) {
            {
                Canvas(Modifier.size(17.dp)) {
                    val width = 2.dp.toPx()
                    val lens = Offset(size.width * 0.40f, size.height * 0.40f)
                    drawCircle(AweiPalette.Muted, size.width * 0.33f, lens, style = Stroke(width))
                    drawLine(
                        AweiPalette.Muted, Offset(size.width * .67f, size.height * .67f),
                        Offset(size.width * .91f, size.height * .91f), width, StrokeCap.Round,
                    )
                }
            }
        } else null,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = AweiPalette.White, unfocusedContainerColor = AweiPalette.White,
            focusedBorderColor = AweiPalette.Primary, unfocusedBorderColor = AweiPalette.Line,
        ),
    )
}

private fun WordTeam.surface(): Color = if (this == WordTeam.A) AweiPalette.Lilac else AweiPalette.Lime

@Composable
private fun WordHeading(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) {
    Text(text, modifier, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, textAlign = align, color = AweiPalette.Ink)
}

@Composable
private fun WordDisplay(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = AweiPalette.Ink)
}

@Composable
private fun WordHint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = AweiPalette.Muted)
}
