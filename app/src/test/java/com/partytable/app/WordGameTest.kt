package com.partytable.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WordGameTest {
    private val entry = WordEntry("风筝", listOf("物品", "户外用品", "休闲娱乐"))

    @Test
    fun answeringTeamDealsFirstAndOnlyOneGuessingSeatSeesTheWord() {
        val initial = WordRound.start(WordSettings(a = 4, b = 3), entry, Random(4))
        var round = initial
        repeat(3) { seat ->
            assertEquals(WordTeam.B, round.viewer)
            assertEquals(seat, round.seat)
            assertEquals(entry.term, round.cardTerm())
            assertEquals(entry.hints, round.entry.hints)
            round = round.nextCard()
        }
        repeat(4) { seat ->
            assertEquals(WordTeam.A, round.viewer)
            assertEquals(seat, round.seat)
            assertEquals(if (seat == initial.spy) entry.term else null, round.cardTerm())
            assertEquals(entry.hints, round.entry.hints)
            round = round.nextCard()
        }
        assertEquals(WordStage.JUDGE, round.stage)
        assertNull(round.cardTerm())
        assertTrue(round.isValid())
    }

    @Test
    fun customHintsRequireAWordAndUpToThreeDistinctGraphemeLimitedClues() {
        val emoji = "👩‍👩‍👦"
        assertEquals(1, WordHintLength.count(emoji))
        assertEquals(emoji.repeat(10), WordHintLength.limit(emoji.repeat(11)))
        assertNull(WordEntry.fromInput(" 彩球 ", listOf(" 物品 ", "", "户外")).validationMessage())
        assertNotNull(WordEntry("彩球", listOf("彩球")).validationMessage())
        assertNotNull(WordEntry("彩球", listOf("物品", "物品")).validationMessage())
        assertNotNull(WordEntry("彩球", listOf("甲", "乙", "丙", "丁")).validationMessage())
        assertNotNull(WordEntry("彩球", listOf("甲".repeat(11))).validationMessage())
        assertNotNull(WordEntry.fromInput("彩球", listOf(" ")).validationMessage())
    }

    @Test
    fun sealsVotesUntilAllAnswerersHaveVoted() {
        var round = WordRound.start(WordSettings(a = 4, b = 3), entry, Random(12))
        assertEquals(round, round.castVote(round.spy))
        assertEquals(round, round.beginVote())
        repeat(7) { round = round.nextCard() }
        round = round.startQuestions()
        assertEquals(0, round.changeCount(-1).questions)
        round = round.changeCount(1).changeCount(1).changeCount(-1)
        assertEquals(1, round.questions)
        round = round.beginVote()
        assertEquals(round, round.castVote(-1))
        val target = round.spy
        val other = (target + 1) % round.settings[round.settings.guessing]
        round = round.castVote(target).castVote(other)
        assertEquals(WordStage.VOTE, round.stage)
        assertNotEquals(WordStage.RESULT, round.stage)
        round = round.castVote(target)
        assertEquals(WordStage.RESULT, round.stage)
        assertEquals(2, round.hitCount)
        assertEquals(1, round.questions)
        assertEquals(round, round.castVote(target))
        assertTrue(round.isValid())
    }

    @Test
    fun swappingMakesAAnswerFirstAndAssignsSpyAmongBPlayers() {
        val settings = WordSettings(a = 3, b = 5, guessing = WordTeam.B)
        val draw = Random(7)
        val spySeats = (1..60).map { WordRound.start(settings, entry, draw) }.onEach {
            assertEquals(WordTeam.A, it.viewer)
        }.map { it.spy }.toSet()
        assertEquals((0 until 5).toSet(), spySeats)
    }
}
