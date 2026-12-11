package com.partytable.app

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

internal enum class BluffRole(val title: String) {
    Guesser("大聪明"),
    Spy("卧底"),
    Bluffer("瞎掰王"),
}

internal enum class BluffPhase { Deal, Discuss, Choose, Result }

internal data class BluffTerm(val term: String, val meaning: String, val clue: String) {
    fun isValid() = term.isNotBlank() && meaning.isNotBlank() && clue.isNotBlank() && term !in clue
}

internal data class BluffSetup(
    val players: Int = 7,
    val guessers: Int = 1,
    val spies: Int = 1,
    val target: Int = 1,
    val names: List<String> = emptyList(),
) {
    val bluffers: Int get() = players - guessers - spies

    fun resized(count: Int): BluffSetup {
        val newCount = count.coerceIn(3, 20)
        val newGuessers = guessers.coerceAtMost(newCount - 2)
        val newSpies = spies.coerceAtMost(newCount - newGuessers - 1)
        return copy(
            players = newCount,
            guessers = newGuessers,
            spies = newSpies,
            target = target.coerceAtMost(newSpies),
        )
    }

    fun withGuessers(count: Int): BluffSetup =
        copy(guessers = count.coerceIn(1, players - spies - 1))

    fun withSpies(count: Int): BluffSetup {
        val newCount = count.coerceIn(1, players - guessers - 1)
        return copy(spies = newCount, target = target.coerceAtMost(newCount))
    }

    fun named(seat: Int, value: String): BluffSetup {
        val updated = MutableList(maxOf(names.size, players)) { names.getOrElse(it) { "" } }
        updated[seat] = value.take(16)
        return copy(names = updated)
    }

    fun label(seat: Int): String {
        val number = "${seat + 1} 号"
        val nickname = names.getOrNull(seat)?.trim().orEmpty()
        return if (nickname.isBlank()) number else "$number · $nickname"
    }

    fun isValid(): Boolean =
        players in 3..20 && guessers >= 1 && spies >= 1 && bluffers >= 1 &&
            target in 1..spies && names.size <= 20 && names.all { it.length <= 16 }
}

internal data class BluffPlayerCard(
    val role: BluffRole,
    val clue: String?,
    val term: String?,
    val meaning: String?,
)

internal data class BluffRound(
    val setup: BluffSetup,
    val entry: BluffTerm,
    val roles: List<BluffRole>,
    val phase: BluffPhase = BluffPhase.Deal,
    val cursor: Int = 0,
    val chosen: Set<Int> = emptySet(),
) {
    val candidates: List<Int> get() = roles.indices.filter { roles[it] != BluffRole.Guesser }
    val matches: Int get() = chosen.count { roles[it] == BluffRole.Spy }
    val won: Boolean get() = phase == BluffPhase.Result && matches == setup.target

    fun cardForCurrentPlayer(): BluffPlayerCard? {
        if (phase != BluffPhase.Deal) return null
        val role = roles[cursor]
        return when (role) {
            BluffRole.Spy -> BluffPlayerCard(role, null, entry.term, entry.meaning)
            else -> BluffPlayerCard(role, entry.clue, null, null)
        }
    }

    fun judgeDetails(): List<Pair<String, String>> {
        if (phase != BluffPhase.Discuss) return emptyList()
        return listOf(
            "卧底" to playersWithRole(BluffRole.Spy),
            "真词条" to entry.term,
            "大聪明" to playersWithRole(BluffRole.Guesser),
        )
    }

    fun playersWithRole(role: BluffRole): String =
        roles.indices.filter { roles[it] == role }.joinToString("、", transform = setup::label)

    fun advance(expectedCursor: Int): BluffRound {
        if (phase != BluffPhase.Deal || expectedCursor != cursor) return this
        if (cursor == roles.lastIndex) return copy(phase = BluffPhase.Discuss, cursor = roles.size)
        return copy(cursor = cursor + 1)
    }

    fun startChoosing(): BluffRound =
        if (phase == BluffPhase.Discuss) copy(phase = BluffPhase.Choose) else this

    fun toggle(seat: Int): BluffRound {
        if (phase != BluffPhase.Choose || seat !in candidates) return this
        if (seat in chosen) return copy(chosen = chosen - seat)
        return if (chosen.size < setup.target) copy(chosen = chosen + seat) else this
    }

    fun submit(): BluffRound =
        if (phase == BluffPhase.Choose && chosen.size == setup.target) {
            copy(phase = BluffPhase.Result)
        } else {
            this
        }

    fun isValid(): Boolean {
        if (!setup.isValid() || !entry.isValid() || roles.size != setup.players) return false
        return roles.count { it == BluffRole.Guesser } == setup.guessers &&
            roles.count { it == BluffRole.Spy } == setup.spies &&
            chosen.size <= setup.target && chosen.all { it in candidates } &&
            when (phase) {
                BluffPhase.Deal -> cursor in roles.indices && chosen.isEmpty()
                BluffPhase.Discuss -> cursor == roles.size && chosen.isEmpty()
                BluffPhase.Choose -> cursor == roles.size
                BluffPhase.Result -> cursor == roles.size && chosen.size == setup.target
            }
    }

    companion object {
        fun deal(setup: BluffSetup, entry: BluffTerm, random: Random = Random.Default): BluffRound {
            require(setup.isValid() && entry.isValid())
            val roles = List(setup.guessers) { BluffRole.Guesser } +
                List(setup.spies) { BluffRole.Spy } + List(setup.bluffers) { BluffRole.Bluffer }
            return BluffRound(setup, entry, roles.shuffled(random))
        }
    }
}

internal fun drawBluffTerm(
    terms: List<BluffTerm>,
    seen: Set<String>,
    previous: String?,
    random: Random = Random.Default,
): Pair<BluffTerm, Set<String>> {
    val unseen = terms.filterNot { it.term in seen }
    if (unseen.isNotEmpty()) {
        val entry = unseen.random(random)
        return entry to (seen + entry.term)
    }
    val nextCycle = terms.filterNot { it.term == previous }.ifEmpty { terms }
    val entry = nextCycle.random(random)
    return entry to setOf(entry.term)
}

private class BluffStorage(private val context: Context) {
    private val preferences = context.getSharedPreferences("bluff_game_v1", Context.MODE_PRIVATE)
    private val terms: List<BluffTerm> by lazy {
        runCatching {
            val deck = JSONArray(context.assets.open("bluff_terms.json").bufferedReader().use { it.readText() })
            List(deck.length()) { deck.getJSONObject(it).toTerm() }.also { entries ->
                require(entries.size == 800 && entries.distinctBy(BluffTerm::term).size == 800)
                require(entries.all(BluffTerm::isValid))
            }
        }.getOrDefault(emptyList())
    }

    fun readSetup(): BluffSetup =
        runCatching { JSONObject(preferences.getString("setup", "") ?: "").toSetup() }
            .getOrNull()?.takeIf(BluffSetup::isValid) ?: BluffSetup()

    fun saveSetup(setup: BluffSetup) {
        preferences.edit().putString("setup", setup.toJson().toString()).apply()
    }

    fun readRound(): BluffRound? = runCatching {
        val saved = preferences.getString("round", null) ?: return@runCatching null
        val json = JSONObject(saved)
        if (json.optInt("version") != 2) return@runCatching null
        val roleNames = json.getJSONArray("roles")
        val selected = json.getJSONArray("chosen")
        BluffRound(
            setup = json.getJSONObject("setup").toSetup(),
            entry = json.getJSONObject("entry").toTerm(),
            roles = List(roleNames.length()) { BluffRole.valueOf(roleNames.getString(it)) },
            phase = BluffPhase.valueOf(json.getString("phase")),
            cursor = json.getInt("cursor"),
            chosen = List(selected.length()) { selected.getInt(it) }.toSet(),
        ).takeIf { it.phase != BluffPhase.Result && it.isValid() }
    }.getOrNull()

    fun saveRound(round: BluffRound?) {
        val editor = preferences.edit()
        if (round == null || round.phase == BluffPhase.Result) editor.remove("round")
        else editor.putString("round", round.toJson().toString())
        editor.apply()
    }

    fun newRound(setup: BluffSetup): BluffRound? {
        if (terms.isEmpty()) return null
        val previous = preferences.getString("last_term", null)
        val seen = preferences.getStringSet("seen_terms", emptySet()).orEmpty()
        val (entry, used) = drawBluffTerm(terms, seen, previous)
        val round = BluffRound.deal(setup, entry)
        preferences.edit()
            .putString("setup", setup.toJson().toString())
            .putString("round", round.toJson().toString())
            .putString("last_term", entry.term)
            .putStringSet("seen_terms", used)
            .apply()
        return round
    }

    private fun JSONObject.toTerm() = BluffTerm(getString("term"), getString("meaning"), getString("clue"))

    private fun BluffTerm.toJson() = JSONObject()
        .put("term", term)
        .put("meaning", meaning)
        .put("clue", clue)

    private fun JSONObject.toSetup(): BluffSetup {
        val names = getJSONArray("names")
        return BluffSetup(
            players = getInt("players"),
            guessers = getInt("judges"),
            spies = getInt("insiders"),
            target = getInt("target"),
            names = List(names.length()) { names.getString(it) },
        )
    }

    private fun BluffSetup.toJson(): JSONObject = JSONObject()
        .put("players", players)
        .put("judges", guessers)
        .put("insiders", spies)
        .put("target", target)
        .put("names", JSONArray(names))

    private fun BluffRound.toJson() = JSONObject()
        .put("version", 2)
        .put("setup", setup.toJson())
        .put("entry", entry.toJson())
        .put("roles", JSONArray(roles.map { it.name }))
        .put("phase", phase.name)
        .put("cursor", cursor)
        .put("chosen", JSONArray(chosen.toList()))
}

@Composable
fun BluffGame(onExit: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val storage = remember(context) { BluffStorage(context.applicationContext) }
    var setup by remember(storage) { mutableStateOf(storage.readSetup()) }
    var savedRound by remember(storage) { mutableStateOf(storage.readRound()) }
    var round by remember(storage) { mutableStateOf<BluffRound?>(null) }
    var shownSeat by remember { mutableStateOf<Int?>(null) }
    var showRules by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmReplace by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    HidePrivateContentOnLeave { shownSeat = null }

    fun updateSetup(updated: BluffSetup) {
        setup = updated
        storage.saveSetup(updated)
    }

    fun updateRound(updated: BluffRound) {
        round = updated
        savedRound = updated.takeUnless { it.phase == BluffPhase.Result }
        storage.saveRound(savedRound)
    }

    fun startRound(config: BluffSetup) {
        shownSeat = null
        val nextRound = storage.newRound(config)
        if (nextRound == null) {
            error = true
            return
        }
        setup = config
        savedRound = nextRound
        round = nextRound
    }

    fun goBack() {
        val hadOpenCard = shownSeat != null
        shownSeat = null
        when {
            hadOpenCard -> Unit
            round == null || round?.phase == BluffPhase.Result -> onExit()
            else -> confirmExit = true
        }
    }

    val rules = {
        shownSeat = null
        showRules = true
    }

    BackHandler { goBack() }
    val active = round
    if (active == null) {
        BluffSetupPage(
            setup = setup,
            saved = savedRound,
            onBack = onExit,
            onRules = rules,
            onSetup = ::updateSetup,
            onResume = {
                shownSeat = null
                round = savedRound
            },
            onDiscard = { confirmDiscard = true },
            onStart = {
                if (round == null) {
                    if (savedRound == null) startRound(setup) else confirmReplace = true
                }
            },
        )
    } else {
        key(active.phase, if (active.phase == BluffPhase.Deal) active.cursor else 0) {
            when (active.phase) {
                BluffPhase.Deal -> BluffDealPage(
                    round = active,
                    revealed = shownSeat == active.cursor,
                    onBack = ::goBack,
                    onRules = rules,
                    onReveal = {
                        if (view.hasWindowFocus() && round == active) shownSeat = active.cursor
                    },
                    onNext = {
                        if (shownSeat == active.cursor && round == active) {
                            shownSeat = null
                            updateRound(active.advance(active.cursor))
                        }
                    },
                )
                BluffPhase.Discuss -> BluffDiscussPage(
                    round = active,
                    onBack = ::goBack,
                    onRules = rules,
                    onChoose = { if (round == active) updateRound(active.startChoosing()) },
                )
                BluffPhase.Choose -> BluffChoosePage(
                    round = active,
                    onBack = ::goBack,
                    onRules = rules,
                    onToggle = { seat -> round?.let { updateRound(it.toggle(seat)) } },
                    onSubmit = { if (round == active) updateRound(active.submit()) },
                )
                BluffPhase.Result -> BluffResultPage(
                    round = active,
                    onBack = onExit,
                    onRules = rules,
                    onAgain = { if (round == active) startRound(active.setup) },
                )
            }
        }
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("瞎掰王怎么玩") },
            text = {
                Text("卧底知道真词条，瞎掰王根据同一条公开线索现编答案。大聪明听完发言和追问后交一份名单，选中的人全是卧底就赢。")
            },
            confirmButton = { TextButton(onClick = { showRules = false }) { Text("知道了") } },
        )
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("先回大厅？") },
            text = { Text("本局进度保存在这台手机，下次打开瞎掰王可以继续。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    onExit()
                }) { Text("保存并返回") }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("继续玩") } },
        )
    }
    if (confirmReplace || confirmDiscard) {
        val replacing = confirmReplace
        val close = {
            confirmReplace = false
            confirmDiscard = false
        }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(if (replacing) "开新局？" else "放弃上一次进度？") },
            text = { Text("上次中途保存的本局记录将被清除。") },
            confirmButton = {
                TextButton(onClick = {
                    close()
                    if (replacing) {
                        startRound(setup)
                    } else {
                        storage.saveRound(null)
                        savedRound = null
                    }
                }) { Text(if (replacing) "开新局" else "放弃进度") }
            },
            dismissButton = { TextButton(onClick = close) { Text("取消") } },
        )
    }
    if (error) {
        AlertDialog(
            onDismissRequest = { error = false },
            title = { Text("词库暂时无法打开") },
            text = { Text("请退出并重新打开应用后再试。") },
            confirmButton = { TextButton(onClick = { error = false }) { Text("知道了") } },
        )
    }
}

@Composable
private fun BluffSetupPage(
    setup: BluffSetup,
    saved: BluffRound?,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onSetup: (BluffSetup) -> Unit,
    onResume: () -> Unit,
    onDiscard: () -> Unit,
    onStart: () -> Unit,
) {
    var rolesOpen by rememberSaveable { mutableStateOf(false) }
    var namesOpen by rememberSaveable { mutableStateOf(false) }

    GamePage(
        title = "瞎掰王",
        onBack = onBack,
        onRules = onRules,
        footer = { GameAction("开始发牌", onStart) },
    ) {
        GamePanel(color = AweiPalette.Sun) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BluffHeading("谁说的是真的？")
                    BluffHint("大聪明听说法，卧底藏真话，其他人现场编。")
                }
                if (LocalDensity.current.fontScale < 1.4f) {
                    AweiCardArt(AweiArt.Bluff, Modifier.size(82.dp))
                }
            }
        }
        if (saved != null) {
            GamePanel(color = AweiPalette.Tint) {
                Text("未完成的游戏", style = MaterialTheme.typography.titleMedium)
                BluffHint(
                    when (saved.phase) {
                        BluffPhase.Deal -> "${saved.setup.players} 人 · 已发 ${saved.cursor} / ${saved.roles.size} 张牌"
                        BluffPhase.Discuss -> "${saved.setup.players} 人 · 轮流发言中"
                        BluffPhase.Choose -> "${saved.setup.players} 人 · 正在指认"
                        BluffPhase.Result -> "${saved.setup.players} 人 · 已结算"
                    },
                )
                GameAction("继续上一次", onResume)
                TextButton(onClick = onDiscard) { Text("放弃进度") }
            }
        }
        GamePanel {
            BluffStepper("玩家人数", setup.players, 3, 20) { onSetup(setup.resized(it)) }
        }
        GamePanel {
            Text("本局身份", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                BluffRoleTile("大聪明", setup.guessers, AweiPalette.Tint, Modifier.weight(1f))
                BluffRoleTile("卧底", setup.spies, AweiPalette.Lime, Modifier.weight(1f))
                BluffRoleTile("瞎掰王", setup.bluffers, AweiPalette.Sun, Modifier.weight(1f))
            }
            BluffDisclosure("调整身份及指认人数", rolesOpen) { rolesOpen = !rolesOpen }
            if (rolesOpen) {
                HorizontalDivider()
                BluffStepper("大聪明", setup.guessers, 1, setup.players - setup.spies - 1) {
                    onSetup(setup.withGuessers(it))
                }
                HorizontalDivider()
                BluffStepper("卧底", setup.spies, 1, setup.players - setup.guessers - 1) {
                    onSetup(setup.withSpies(it))
                }
                HorizontalDivider()
                BluffStepper("指认人数", setup.target, 1, setup.spies) {
                    onSetup(setup.copy(target = it))
                }
            }
        }
        GamePanel {
            BluffDisclosure("玩家昵称", namesOpen) { namesOpen = !namesOpen }
            if (namesOpen) {
                repeat(setup.players) { seat ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("${seat + 1} 号", modifier = Modifier.weight(1f))
                        OutlinedTextField(
                            value = setup.names.getOrElse(seat) { "" },
                            onValueChange = { onSetup(setup.named(seat, it)) },
                            placeholder = { Text("昵称选填") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                                .semantics { contentDescription = "${seat + 1} 号玩家昵称" },
                            shape = RoundedCornerShape(10.dp),
                        )
                    }
                }
                if (setup.names.any(String::isNotBlank)) {
                    TextButton(onClick = { onSetup(setup.copy(names = emptyList())) }) {
                        Text("重置昵称")
                    }
                }
            }
        }
    }
}

@Composable
private fun BluffRoleTile(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = color) {
        Column(
            modifier = Modifier.heightIn(min = 64.dp).padding(7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            Text("$count 人", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun BluffDisclosure(label: String, expanded: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics { stateDescription = if (expanded) "已展开" else "已折叠" },
    ) {
        Row(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (expanded) "▾" else "▸", color = AweiPalette.PurpleText)
            Text(label, style = MaterialTheme.typography.labelLarge, color = AweiPalette.PurpleText)
        }
    }
}

@Composable
private fun BluffStepper(
    label: String,
    value: Int,
    minimum: Int,
    maximum: Int,
    onValue: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        BluffStepButton("−", "$label 减一", value > minimum) { onValue(value - 1) }
        Text(
            "$value",
            Modifier.widthIn(min = 31.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        BluffStepButton("+", "$label 加一", value < maximum) { onValue(value + 1) }
    }
}

@Composable
private fun BluffStepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        border = BorderStroke(1.dp, AweiPalette.Line),
        shape = RoundedCornerShape(13.dp),
    ) {
        Text(
            symbol,
            style = MaterialTheme.typography.titleLarge,
            color = if (enabled) AweiPalette.PurpleText else AweiPalette.Muted.copy(alpha = 0.5f),
        )
    }
}

@Composable
private fun BluffDealPage(
    round: BluffRound,
    revealed: Boolean,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onReveal: () -> Unit,
    onNext: () -> Unit,
) {
    val seat = round.cursor
    val card = if (revealed) round.cardForCurrentPlayer() else null
    GamePage(
        title = "瞎掰王 · 发牌",
        subtitle = "第 ${seat + 1} / ${round.roles.size} 位",
        onBack = onBack,
        onRules = onRules,
        footer = {
            if (card == null) {
                GameAction("我已接过手机，查看牌", onReveal)
            } else {
                val button = if (seat == round.roles.lastIndex) "收好牌，开始发言" else "收好牌，交给下一位"
                GameAction(button, onNext)
            }
        },
    ) {
        val progress = (seat + 1).toFloat() / round.roles.size
        Box(
            Modifier.fillMaxWidth().height(5.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AweiPalette.Lilac)
                .semantics {
                    contentDescription = "发牌进度"
                    progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                },
        ) {
            Box(Modifier.fillMaxWidth(progress).height(5.dp).background(AweiPalette.Primary))
        }
        if (card == null) {
            GamePanel(color = AweiPalette.Lilac) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 215.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    AweiCardArt(AweiArt.Handoff, Modifier.size(110.dp, 91.dp))
                    BluffHeading("交给 ${round.setup.label(seat)}", align = TextAlign.Center)
                    BluffHint("拿到手机后再看牌。")
                }
            }
        } else {
            BluffFaceCard(card)
        }
    }
}

@Composable
private fun BluffFaceCard(card: BluffPlayerCard) {
    val (color, instruction) = when (card.role) {
        BluffRole.Guesser -> AweiPalette.Lilac to "听大家的说法，找出拿到真词条的人。"
        BluffRole.Spy -> AweiPalette.Lime to "记好真词条，然后和大家一样说一个版本。"
        BluffRole.Bluffer -> AweiPalette.Sun to "根据公开线索编一个说法，尽量让大聪明相信你。"
    }
    GamePanel(color = color) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 218.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            BluffBadge(card.role.title)
            if (card.term != null) {
                Text("真正词条", style = MaterialTheme.typography.titleMedium)
                Text(card.term, style = MaterialTheme.typography.headlineLarge)
                card.meaning?.let { BluffHint(it) }
            } else {
                Text("公开线索", style = MaterialTheme.typography.titleMedium)
                BluffHeading(card.clue.orEmpty())
            }
            BluffHint(instruction)
        }
    }
}

@Composable
private fun BluffDiscussPage(
    round: BluffRound,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onChoose: () -> Unit,
) {
    GamePage(
        title = "瞎掰王",
        subtitle = "已发完牌 · 发言中",
        onBack = onBack,
        onRules = onRules,
        footer = { GameAction("发言结束，大聪明来猜", onChoose) },
    ) {
        GamePanel(color = AweiPalette.Sun) {
            BluffBadge("公开线索")
            BluffHeading(round.entry.clue)
            BluffHint("轮流说你的答案，再补一个让人相信的细节。")
        }
        JudgePeekPanel(round.judgeDetails(), handoffLabel = "请先把手机交给裁判")
    }
}

@Composable
private fun BluffChoosePage(
    round: BluffRound,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onToggle: (Int) -> Unit,
    onSubmit: () -> Unit,
) {
    GamePage(
        title = "瞎掰王",
        subtitle = "大聪明指认",
        onBack = onBack,
        onRules = onRules,
        footer = {
            GameAction("提交指认，揭晓身份", onSubmit, enabled = round.chosen.size == round.setup.target)
        },
    ) {
        GamePanel {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("谁拿到了真词条？", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                BluffBadge("${round.chosen.size} / ${round.setup.target}")
            }
            BluffHint("把手机交给大聪明，商量后选 ${round.setup.target} 位。")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                round.candidates.chunked(2).forEach { seats ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (seat in seats) {
                            BluffSeat(
                                label = round.setup.label(seat),
                                isSelected = seat in round.chosen,
                                enabled = seat in round.chosen || round.chosen.size < round.setup.target,
                                onClick = { onToggle(seat) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (seats.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun BluffSeat(label: String, isSelected: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp).semantics { selected = isSelected },
        color = if (isSelected) AweiPalette.Lilac else AweiPalette.White,
        border = BorderStroke(1.dp, if (isSelected) AweiPalette.Primary else AweiPalette.Line),
        shape = RoundedCornerShape(13.dp),
    ) {
        Box(Modifier.padding(horizontal = 9.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                if (isSelected) "$label ✓" else label,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) AweiPalette.Ink else AweiPalette.Muted,
            )
        }
    }
}

@Composable
private fun BluffResultPage(
    round: BluffRound,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onAgain: () -> Unit,
) {
    GamePage(
        title = "瞎掰王 · 结果揭晓",
        onBack = onBack,
        onRules = onRules,
        footer = { GameAction("原班人马，再来一局", onAgain) },
    ) {
        GamePanel(color = AweiPalette.Lime) {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 122.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                BluffHint("指认命中 ${round.matches} / ${round.setup.target} 位")
                BluffHeading(if (round.won) "大聪明赢了！" else "瞎掰王骗过了大聪明！")
            }
        }
        GamePanel(color = AweiPalette.Sun) {
            BluffBadge("真词条")
            BluffHeading(round.entry.term)
            BluffHint(round.entry.meaning)
        }
        GamePanel {
            Text("身份揭晓", style = MaterialTheme.typography.titleMedium)
            BluffResultLine("卧底", round.playersWithRole(BluffRole.Spy))
            HorizontalDivider(color = AweiPalette.Line)
            BluffResultLine("大聪明", round.playersWithRole(BluffRole.Guesser))
            HorizontalDivider(color = AweiPalette.Line)
            BluffResultLine("大聪明选了", round.chosen.sorted().joinToString("、", transform = round.setup::label))
        }
    }
}

@Composable
private fun BluffResultLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

@Composable
private fun BluffBadge(label: String) {
    Surface(color = AweiPalette.White.copy(alpha = 0.72f), shape = RoundedCornerShape(20.dp)) {
        Text(label, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun BluffHeading(label: String, align: TextAlign = TextAlign.Start) {
    Text(label, style = MaterialTheme.typography.headlineMedium, textAlign = align)
}

@Composable
private fun BluffHint(label: String) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = AweiPalette.Muted)
}
