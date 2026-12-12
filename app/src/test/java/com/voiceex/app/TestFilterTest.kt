package com.voiceex.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TestFilterTest {
    @Test
    fun rangesAreInclusiveAndSupportOneSidedAndEqualBounds() {
        assertTrue(TestFilterRange(10, 20).contains(10))
        assertTrue(TestFilterRange(10, 20).contains(20))
        assertFalse(TestFilterRange(10, 20).contains(9))
        assertFalse(TestFilterRange(10, 20).contains(21))
        assertTrue(TestFilterRange(10, null).contains(10))
        assertFalse(TestFilterRange(10, null).contains(9))
        assertTrue(TestFilterRange(null, 10).contains(10))
        assertFalse(TestFilterRange(null, 10).contains(11))
        assertTrue(TestFilterRange(10, 10).contains(10))
        assertFalse(TestFilterRange(10, 10).contains(9))
    }

    @Test
    fun rangesWithinEachConditionAreOrAndConditionGroupsAreAnd() {
        val filter = TestFilter(
            id = "test",
            name = "test",
            questionRanges = listOf(TestFilterRange(5, 10), TestFilterRange(20, 20)),
            sessionIds = setOf(3),
            errorRanges = listOf(TestFilterRange(3, 5), TestFilterRange(8, 8)),
            passiveErrorRanges = listOf(TestFilterRange(10, 20)),
        )

        assertTrue(filter.matches(6, 4, 15, emptySet()))
        assertTrue(filter.matches(20, 8, 10, emptySet()))
        assertTrue(filter.matches(42, 3, 20, setOf(42)))
        assertFalse(filter.matches(6, 2, 15, emptySet()))
        assertFalse(filter.matches(6, 4, 21, emptySet()))
        assertFalse(filter.matches(42, 4, 15, emptySet()))
    }

    @Test
    fun noConditionsLeaveTheQuestionSetUnfiltered() {
        val filter = TestFilter(id = "empty", name = "empty")

        assertFalse(filter.hasConditions)
        assertTrue(filter.matches(99, 999, -5, emptySet()))
    }
}
