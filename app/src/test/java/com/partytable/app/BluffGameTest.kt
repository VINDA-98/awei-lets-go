package com.partytable.app

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BluffGameTest {
    private val sample = BluffTerm("阿月浑子", "也叫开心果。", "一种常见零食，正式名称有四个字。")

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
    fun onlySpiesSeeTheWordAndJudgeDetailsAreAvailableOnlyDuringDiscussion() {
        var round = BluffRound.deal(
            BluffSetup(players = 7, guessers = 2, spies = 2).named(1, "小张"),
            sample,
            Random(11),
        )
        for (seat in round.roles.indices) {
            val card = requireNotNull(round.cardForCurrentPlayer())
            assertTrue(round.judgeDetails().isEmpty())
            if (card.role == BluffRole.Spy) {
                assertEquals(sample.term, card.term)
                assertEquals(sample.meaning, card.meaning)
            } else {
                assertEquals(sample.clue, card.clue)
                assertNull(card.term)
                assertNull(card.meaning)
            }
            round = round.advance(seat)
        }

        assertNull(round.cardForCurrentPlayer())
        val details = round.judgeDetails().toMap()
        assertEquals(sample.term, details["真词条"])
        assertEquals(round.playersWithRole(BluffRole.Spy), details["卧底"])
        assertEquals(round.playersWithRole(BluffRole.Guesser), details["大聪明"])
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
        val terms = listOf(
            sample,
            BluffTerm("王不留行", "石竹科植物麦蓝菜的成熟种子。", "名字像一句命令，实际和植物有关。"),
            BluffTerm("海玻璃", "玻璃碎片经海浪磨圆后的样子。", "一种能在海边捡到的东西。"),
        )
        val drawn = mutableListOf<String>()
        var seen = emptySet<String>()
        val rng = Random(14)
        repeat(4) {
            val (entry, used) = drawBluffTerm(terms, seen, drawn.lastOrNull(), rng)
            drawn += entry.term
            seen = used
        }

        assertEquals(3, drawn.take(3).toSet().size)
        assertNotEquals(drawn[2], drawn[3])
        assertEquals(setOf(drawn[3]), seen)
    }

    private fun dealAll(round: BluffRound): BluffRound =
        (round.cursor until round.roles.size).fold(round) { current, seat ->
            current.advance(expectedCursor = seat)
        }
}
