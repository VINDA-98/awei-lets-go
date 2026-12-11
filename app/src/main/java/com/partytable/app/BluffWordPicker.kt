package com.partytable.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private enum class PickerPage { Library, BuiltInReview, Custom, CustomReview }
private const val TermsPerPage = 8

@Composable
internal fun BluffWordPicker(
    terms: List<String>,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onRandomTerm: (String?) -> String?,
    onStartBuiltIn: (String) -> Unit,
    onStartCustom: (String, String) -> Unit,
) {
    val view = LocalView.current
    var privatePage by remember { mutableStateOf(PickerPage.Library) }
    var hasPhone by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var pageIndex by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<String?>(null) }
    var customTerm by remember { mutableStateOf("") }
    var customMeaning by remember { mutableStateOf("") }

    HidePrivateContentOnLeave { hasPhone = false }

    fun goBack() {
        if (!hasPhone) {
            onBack()
        } else {
            when (privatePage) {
                PickerPage.Library -> hasPhone = false
                PickerPage.BuiltInReview, PickerPage.Custom -> privatePage = PickerPage.Library
                PickerPage.CustomReview -> privatePage = PickerPage.Custom
            }
        }
    }

    fun select(name: String) {
        selected = name
        privatePage = PickerPage.BuiltInReview
    }

    BackHandler { goBack() }

    if (!hasPhone) {
        val resumeDraft = privatePage != PickerPage.Library
        GamePage(
            title = "裁判选词", subtitle = "发牌前选定本局词条", onBack = onBack, onRules = onRules,
            footer = {
                GameAction(if (resumeDraft) "我已接过手机，继续选词" else "我已接过手机，打开词库", {
                    if (view.hasWindowFocus()) hasPhone = true
                })
            },
        ) {
            GamePanel(color = AweiPalette.Lilac) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 215.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AweiCardArt(AweiArt.Handoff, Modifier.size(110.dp, 91.dp))
                    Text("请把手机交给裁判", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    PickerHint("裁判先选词或自定义出题，然后再传手机发牌。", align = TextAlign.Center)
                }
            }
        }
        return
    }

    when (privatePage) {
        PickerPage.Library -> BluffLibraryPage(
            terms = terms,
            query = query,
            pageIndex = pageIndex,
            onBack = ::goBack,
            onRules = onRules,
            onQuery = { query = it; pageIndex = 0 },
            onPage = { pageIndex = it },
            onRandom = { onRandomTerm(null)?.let(::select) },
            onCustom = { privatePage = PickerPage.Custom },
            onChoose = ::select,
        )
        PickerPage.BuiltInReview -> {
            val name = requireNotNull(selected)
            BluffPickerReview(
                name = name, custom = false, onBack = ::goBack, onRules = onRules,
                onChange = { onRandomTerm(name)?.let(::select) },
                onStart = { if (view.hasWindowFocus()) onStartBuiltIn(name) },
            )
        }
        PickerPage.Custom -> BluffCustomTermPage(
            word = customTerm, meaning = customMeaning, onWord = { customTerm = it },
            onMeaning = { customMeaning = it }, onBack = ::goBack, onRules = onRules,
            onReview = { privatePage = PickerPage.CustomReview },
        )
        PickerPage.CustomReview -> BluffPickerReview(
            name = customTerm.trim(), custom = true, onBack = ::goBack, onRules = onRules, onChange = ::goBack,
            onStart = { if (view.hasWindowFocus()) onStartCustom(customTerm.trim(), customMeaning.trim()) },
        )
    }
}

@Composable
private fun BluffLibraryPage(
    terms: List<String>,
    query: String,
    pageIndex: Int,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onQuery: (String) -> Unit,
    onPage: (Int) -> Unit,
    onRandom: () -> Unit,
    onCustom: () -> Unit,
    onChoose: (String) -> Unit,
) {
    val matches = remember(terms, query) {
        val pieces = query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        if (pieces.isEmpty()) terms else terms.filter { name -> pieces.all { name.contains(it, ignoreCase = true) } }
    }
    val pageCount = (matches.size + TermsPerPage - 1) / TermsPerPage
    val current = pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val navigation: (@Composable () -> Unit)? = if (pageCount <= 1) null else {
        {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameAction("上一页", { onPage(current - 1) }, Modifier.weight(1f), enabled = current > 0, secondary = true)
                PickerHint("${current + 1} / $pageCount", align = TextAlign.Center)
                GameAction("下一页", { onPage(current + 1) }, Modifier.weight(1f), enabled = current + 1 < pageCount, secondary = true)
            }
        }
    }

    GamePage(
        title = "裁判选词", subtitle = "内置词库",
        onBack = onBack, onRules = onRules, footer = navigation,
    ) {
        GamePanel(color = AweiPalette.Lilac) {
            Text("选择本局词条", style = MaterialTheme.typography.titleMedium)
            PickerInput(query, onQuery, "搜索词条", "输入词名搜索", ImeAction.Search)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 250.dp || LocalDensity.current.fontScale >= 1.4f) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameAction("随机抽一个", onRandom, enabled = terms.isNotEmpty())
                        GameAction("自定义词条", onCustom, secondary = true)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameAction("随机抽一个", onRandom, Modifier.weight(1f), enabled = terms.isNotEmpty())
                        GameAction("自定义词条", onCustom, Modifier.weight(1f), secondary = true)
                    }
                }
            }
        }
        if (matches.isEmpty()) {
            GamePanel(color = AweiPalette.Tint) {
                Text(if (terms.isEmpty()) "内置词库暂时无法打开" else "没找到词条", style = MaterialTheme.typography.titleMedium)
                PickerHint(if (terms.isEmpty()) "裁判也可以自定义出题。" else "换个关键词试试，或者自定义一个词条。")
            }
        } else {
            PickerHint(if (query.isBlank()) "共 ${terms.size} 个词条" else "找到 ${matches.size} 个词条")
            val first = current * TermsPerPage
            val pageTerms = matches.subList(first, (first + TermsPerPage).coerceAtMost(matches.size))
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                color = AweiPalette.White, border = BorderStroke(1.dp, AweiPalette.Line),
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 3.dp)) {
                    pageTerms.forEachIndexed { index, name ->
                        Surface(onClick = { onChoose(name) }, color = AweiPalette.White) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 6.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "›", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge,
                                    color = AweiPalette.Primary, fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (index < pageTerms.lastIndex) HorizontalDivider(color = AweiPalette.Line)
                    }
                }
            }
        }
    }
}

@Composable
private fun BluffCustomTermPage(
    word: String,
    meaning: String,
    onWord: (String) -> Unit,
    onMeaning: (String) -> Unit,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onReview: () -> Unit,
) {
    GamePage(
        title = "自定义词条", subtitle = "裁判出题", onBack = onBack, onRules = onRules,
        footer = { GameAction("确认自定义词条", onReview, enabled = word.isNotBlank() && meaning.isNotBlank()) },
    ) {
        GamePanel(color = AweiPalette.Sun) {
            Text("由裁判填写词名和真实释义", style = MaterialTheme.typography.titleMedium)
            PickerHint("发牌时所有人都看到词名，真实释义只在卧底的牌面显示。")
        }
        GamePanel {
            Text("词条名称", style = MaterialTheme.typography.titleMedium)
            PickerInput(word, onWord, "词条名称", "输入大家看到的词名", ImeAction.Next)
            Text("真实释义", style = MaterialTheme.typography.titleMedium)
            PickerInput(meaning, onMeaning, "真实释义", "输入这个词的真实意思", ImeAction.Done, multiline = true)
        }
    }
}

@Composable
private fun BluffPickerReview(
    name: String,
    custom: Boolean,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onChange: () -> Unit,
    onStart: () -> Unit,
) {
    GamePage(
        title = "确认本局词条", subtitle = if (custom) "自定义词条" else "内置词库", onBack = onBack, onRules = onRules,
        footer = { GameAction(if (custom) "用此词条开始发牌" else "选定此词，开始发牌", onStart) },
    ) {
        GamePanel(color = AweiPalette.Sun) {
            Text("本局词条", style = MaterialTheme.typography.titleMedium)
            Text(name, style = MaterialTheme.typography.headlineMedium)
            PickerHint(if (custom) "真实释义已填写。发牌时由卧底查看。" else "裁判只看词名。发牌时由卧底查看真实释义。")
        }
        GameAction(if (custom) "修改自定义词条" else "随机换一个", onChange, secondary = true)
    }
}

@Composable
private fun PickerInput(
    value: String,
    onValueChange: (String) -> Unit,
    description: String,
    placeholder: String,
    imeAction: ImeAction,
    multiline: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
        placeholder = { Text(placeholder, color = AweiPalette.Muted) },
        singleLine = !multiline, minLines = if (multiline) 3 else 1, maxLines = if (multiline) 5 else 1,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(imeAction = imeAction, autoCorrectEnabled = false),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = AweiPalette.White, unfocusedContainerColor = AweiPalette.White,
            focusedBorderColor = AweiPalette.Primary, unfocusedBorderColor = AweiPalette.Line,
        ),
    )
}

@Composable
private fun PickerHint(text: String, align: TextAlign? = null) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = AweiPalette.Muted, textAlign = align)
}
