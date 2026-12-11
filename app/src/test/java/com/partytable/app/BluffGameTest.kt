package com.partytable.app

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BluffGameTest {
    private val sample = BluffTerm("阿月浑子", "也叫开心果。")

    @Test
    fun resizingPreservesOneOfEachRole() {
        val custom = BluffSetup(players = 20, guessers = 10, spies = 7, target = 7)
        val smaller = custom.resized(4)

        assertTrue(smaller.isValid())
        assertEquals(2, smaller.guessers)
        assertEquals(1, smaller.spies)
        assertEquals(1, smaller.bluffers)
        assertEquals(1, smaller.target)
    }

    @Test
    fun afterFinishingASeatASecondTapCannotSkipTheNextSeat() {
        val round = BluffRound.deal(BluffSetup(), sample, Random(10))
        val afterFirst = round.advance(expectedCursor = 0)
        assertEquals(1, afterFirst.cursor)
        assertEquals(afterFirst, afterFirst.advance(expectedCursor = 0))

        val dealt = dealAll(afterFirst)
        assertEquals(BluffPhase.Discuss, dealt.phase)
        assertTrue(dealt.isValid())
    }

    @Test
    fun allPlayersSeeTheSameTermAndOnlySpiesSeeItsMeaning() {
        var round = BluffRound.deal(
            BluffSetup(players = 7, guessers = 2, spies = 2).named(1, "小张"),
            sample,
            Random(11),
        )
        for (seat in round.roles.indices) {
            val card = requireNotNull(round.cardForCurrentPlayer())
            assertTrue(round.judgeDetails().isEmpty())
            assertEquals(round.roles[seat], card.role)
            assertEquals(sample.term, card.term)
            assertEquals(sample.meaning.takeIf { card.role == BluffRole.Spy }, card.meaning)
            round = round.advance(seat)
        }

        assertNull(round.cardForCurrentPlayer())
        assertEquals(
            mapOf(
                "本局词条" to sample.term,
                "卧底" to round.playersWithRole(BluffRole.Spy),
                "大聪明" to round.playersWithRole(BluffRole.Guesser),
            ),
            round.judgeDetails().toMap(),
        )
        assertTrue(round.startChoosing().judgeDetails().isEmpty())
    }

    @Test
    fun shortlistMustHaveExactlyTheTargetNumberOfSpies() {
        val setup = BluffSetup(players = 6, guessers = 2, spies = 2, target = 1)
        val choosing = dealAll(BluffRound.deal(setup, sample, Random(12))).startChoosing()
        val guesser = choosing.roles.indexOf(BluffRole.Guesser)
        val spy = choosing.roles.indexOf(BluffRole.Spy)
        val bluffer = choosing.roles.indexOf(BluffRole.Bluffer)

        assertEquals(choosing, choosing.toggle(guesser).submit())
        assertEquals(choosing.toggle(spy), choosing.toggle(spy).toggle(bluffer))
        assertTrue(choosing.toggle(spy).submit().won)
        assertFalse(choosing.toggle(bluffer).submit().won)
    }

    @Test
    fun whenTwoSpiesAreRequestedPartiallyCorrectGuessesLose() {
        val setup = BluffSetup(players = 7, guessers = 1, spies = 3, target = 2)
        val choosing = dealAll(BluffRound.deal(setup, sample, Random(13))).startChoosing()
        val spies = choosing.roles.indices.filter { choosing.roles[it] == BluffRole.Spy }
        val bluffer = choosing.roles.indexOf(BluffRole.Bluffer)
        val partial = choosing.toggle(spies[0]).toggle(bluffer).submit()
        val enough = choosing.toggle(spies[0]).toggle(spies[1]).submit()

        assertEquals(1, partial.matches)
        assertFalse(partial.won)
        assertTrue(enough.won)
        assertTrue(enough.isValid())
    }

    @Test
    fun theWordDeckDoesNotRepeatBeforeResetOrAcrossTheBoundary() {
        val terms = listOf(sample.term, "王不留行", "海玻璃")
        val drawn = mutableListOf<String>()
        var seen = emptySet<String>()
        val rng = Random(14)
        repeat(4) {
            val suggested = requireNotNull(suggestBluffTerm(terms, seen, drawn.lastOrNull(), null, rng))
            drawn += suggested
            seen = recordBluffTerm(terms, seen, suggested)
        }

        assertEquals(3, drawn.take(3).toSet().size)
        assertNotEquals(drawn[2], drawn[3])
        assertEquals(setOf(drawn[3]), seen)
    }

    @Test
    fun aSuggestionDoesNotUseAWordUntilTheJudgeConfirms() {
        val terms = listOf(sample.term, "王不留行", "海玻璃")
        val seen = setOf("王不留行", "已下架的旧词")
        val first = requireNotNull(suggestBluffTerm(terms, seen, "王不留行", null, Random(1)))
        val other = requireNotNull(suggestBluffTerm(terms, seen, "王不留行", first, Random(1)))

        assertNotEquals(first, other)
        assertEquals(other, suggestBluffTerm(terms, seen, "王不留行", first, Random(1)))

        val updated = recordBluffTerm(terms, seen, other)
        assertEquals(setOf("王不留行", other), updated)
        assertEquals(first, suggestBluffTerm(terms, updated, other, null, Random(1)))
        assertNotEquals(first, suggestBluffTerm(terms, updated, other, first, Random(1)))
    }

    private fun dealAll(round: BluffRound): BluffRound =
        (round.cursor until round.roles.size).fold(round) { current, seat ->
            current.advance(expectedCursor = seat)
        }
}
