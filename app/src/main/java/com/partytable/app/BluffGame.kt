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

internal data class BluffTerm(val term: String, val meaning: String) {
    fun isValid() = term.isNotBlank() && meaning.isNotBlank()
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
    val term: String,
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
        return BluffPlayerCard(role, entry.term, entry.meaning.takeIf { role == BluffRole.Spy })
    }

    fun judgeDetails(): List<Pair<String, String>> {
        if (phase != BluffPhase.Discuss) return emptyList()
        return listOf(
            "卧底" to playersWithRole(BluffRole.Spy),
            "本局词条" to entry.term,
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

internal fun suggestBluffTerm(
    terms: List<String>,
    seen: Set<String>,
    previous: String?,
    excluding: String?,
    random: Random = Random.Default,
): String? {
    val choices = terms.filterNot { it == excluding }.ifEmpty { terms }
    return choices.filterNot { it in seen }.ifEmpty {
        choices.filterNot { it == previous }.ifEmpty { choices }
    }.randomOrNull(random)
}

internal fun recordBluffTerm(terms: List<String>, seen: Set<String>, term: String): Set<String> {
    val used = terms.filterTo(mutableSetOf()) { it in seen }
    if (used.size == terms.size) used.clear()
    used.add(term)
    return used
}

private class BluffStorage(private val context: Context) {
    private val preferences = context.getSharedPreferences("bluff_game_v1", Context.MODE_PRIVATE)
    private val terms: Map<String, BluffTerm> by lazy {
        runCatching {
            val deck = JSONArray(context.assets.open("bluff_terms.json").bufferedReader().use { it.readText() })
            List(deck.length()) { deck.getJSONObject(it).toTerm() }.also { entries ->
                require(entries.size == 2_000 && entries.distinctBy(BluffTerm::term).size == entries.size)
                require(entries.all(BluffTerm::isValid))
            }.associateBy(BluffTerm::term)
        }.getOrDefault(emptyMap())
    }

    val termNames: List<String> by lazy { terms.keys.toList() }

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

    fun suggestTerm(excluding: String?): String? = suggestBluffTerm(
        terms = termNames,
        seen = seenTerms(),
        previous = preferences.getString("last_term", null),
        excluding = excluding,
    )

    fun newLibraryRound(setup: BluffSetup, term: String): BluffRound? =
        terms[term]?.let { createRound(setup, it, fromLibrary = true) }

    fun newCustomRound(setup: BluffSetup, term: String, meaning: String): BluffRound? {
        val entry = BluffTerm(term.trim(), meaning.trim())
        return entry.takeIf(BluffTerm::isValid)?.let { createRound(setup, it, fromLibrary = false) }
    }

    private fun createRound(setup: BluffSetup, entry: BluffTerm, fromLibrary: Boolean): BluffRound {
        val round = BluffRound.deal(setup, entry)
        val editor = preferences.edit()
            .putString("setup", setup.toJson().toString())
            .putString("round", round.toJson().toString())
        if (fromLibrary) {
            editor.putString("last_term", entry.term)
                .putStringSet("seen_terms", recordBluffTerm(termNames, seenTerms(), entry.term))
        }
        editor.apply()
        return round
    }

    private fun seenTerms() = preferences.getStringSet("seen_terms", emptySet()).orEmpty()

    private fun JSONObject.toTerm() = BluffTerm(getString("term"), getString("meaning"))

    private fun BluffTerm.toJson() = JSONObject()
        .put("term", term)
        .put("meaning", meaning)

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
    var selectingTerm by rememberSaveable { mutableStateOf(false) }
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

    fun startRound(create: () -> BluffRound?) {
        if (!selectingTerm) return
        val nextRound = create()
        if (nextRound == null) {
            error = true
            return
        }
        selectingTerm = false
        shownSeat = null
        setup = nextRound.setup
        savedRound = nextRound
        round = nextRound
    }

    fun goBack() {
        val hadOpenCard = shownSeat != null
        shownSeat = null
        when {
            selectingTerm -> selectingTerm = false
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
    if (selectingTerm) {
        val selectionSetup = active?.setup ?: setup
        BluffWordPicker(
            terms = storage.termNames,
            onBack = { selectingTerm = false },
            onRules = rules,
            onRandomTerm = storage::suggestTerm,
            onStartBuiltIn = { term -> startRound { storage.newLibraryRound(selectionSetup, term) } },
            onStartCustom = { term, meaning -> startRound { storage.newCustomRound(selectionSetup, term, meaning) } },
        )
    } else if (active == null) {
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
                    if (savedRound == null) selectingTerm = true else confirmReplace = true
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
                    onAgain = { if (round == active) selectingTerm = true },
                )
            }
        }
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("瞎掰王怎么玩") },
            text = {
                Text("裁判先从词库选词，也可以自定义词条和释义。确认后开始发牌。\n\n所有人看到同一个词条。卧底还会看到真实释义，发言时要说出词条本来的意思。瞎掰王围绕词条编故事。大聪明听完发言后，选出说法最像真实释义的人。选中的人全是卧底就赢。")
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
            text = {
                Text(if (replacing) "新一局开始发牌后，会替换上次保存的进度。" else "上次中途保存的本局记录将被清除。")
            },
            confirmButton = {
                TextButton(onClick = {
                    close()
                    if (replacing) {
                        selectingTerm = true
                    } else {
                        storage.saveRound(null)
                        savedRound = null
                    }
                }) { Text(if (replacing) "去裁判选词" else "放弃进度") }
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
        footer = { GameAction("去裁判选词", onStart) },
    ) {
        GamePanel(color = AweiPalette.Sun) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BluffHeading("谁说的是真的？")
                    BluffHint("同一个词条，卧底讲真意思，瞎掰王现场编。")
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
        BluffRole.Guesser -> AweiPalette.Lilac to "听完每个人的故事，找出讲得最像真实释义的人。"
        BluffRole.Spy -> AweiPalette.Lime to "发言时用自己的话说出这个词条的真实意思。"
        BluffRole.Bluffer -> AweiPalette.Sun to "围绕这个词条编个故事，讲得越像真的越好。"
    }
    GamePanel(color = color) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 218.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            BluffBadge(card.role.title)
            Text("本局词条", style = MaterialTheme.typography.titleMedium)
            Text(card.term, style = MaterialTheme.typography.headlineLarge)
            card.meaning?.let {
                Text("真实释义", style = MaterialTheme.typography.titleMedium)
                Text(it, style = MaterialTheme.typography.bodyLarge)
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
            BluffBadge("本局词条")
            BluffHeading(round.entry.term)
            BluffHint("围绕这个词条轮流讲故事。大聪明听听谁说得最像真的。")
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
                Text("谁说的是词条的真实意思？", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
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
        footer = { GameAction("原班人马，再选一词", onAgain) },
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
            BluffBadge("本局词条")
            BluffHeading(round.entry.term)
            Text("真实释义", style = MaterialTheme.typography.titleMedium)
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
