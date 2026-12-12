package com.voiceex.app

import org.json.JSONArray
import org.json.JSONObject

internal data class TestFilterRange(
    val lowerBound: Long? = null,
    val upperBound: Long? = null,
) {
    fun contains(value: Long): Boolean =
        (lowerBound == null || value >= lowerBound) &&
            (upperBound == null || value <= upperBound)

    val isEmpty: Boolean
        get() = lowerBound == null && upperBound == null
}

internal data class TestFilter(
    val id: String,
    val name: String,
    val questionRanges: List<TestFilterRange> = emptyList(),
    val sessionIds: Set<Long> = emptySet(),
    val errorRanges: List<TestFilterRange> = emptyList(),
    val passiveErrorRanges: List<TestFilterRange> = emptyList(),
) {
    val hasConditions: Boolean
        get() = questionRanges.any { !it.isEmpty } ||
            sessionIds.isNotEmpty() ||
            errorRanges.any { !it.isEmpty } ||
            passiveErrorRanges.any { !it.isEmpty }

    fun matches(
        questionId: Long,
        errorCount: Int,
        passiveErrorCount: Int,
        questionIdsFromSessions: Set<Long>,
    ): Boolean {
        val activeQuestionRanges = questionRanges.filterNot(TestFilterRange::isEmpty)
        if (activeQuestionRanges.isNotEmpty() || sessionIds.isNotEmpty()) {
            val matchesRange = activeQuestionRanges.any { it.contains(questionId) }
            if (!matchesRange && questionId !in questionIdsFromSessions) return false
        }
        val activeErrorRanges = errorRanges.filterNot(TestFilterRange::isEmpty)
        if (activeErrorRanges.isNotEmpty() && activeErrorRanges.none { it.contains(errorCount.toLong()) }) {
            return false
        }
        val activePassiveRanges = passiveErrorRanges.filterNot(TestFilterRange::isEmpty)
        if (activePassiveRanges.isNotEmpty() &&
            activePassiveRanges.none { it.contains(passiveErrorCount.toLong()) }
        ) {
            return false
        }
        return true
    }
}

internal data class TestFilterSession(
    val id: Long,
    val startedAt: Long,
    val questionCount: Int,
)

internal fun encodeTestFilters(filters: List<TestFilter>): String =
    JSONArray().apply {
        filters.forEach { filter ->
            put(
                JSONObject()
                    .put("id", filter.id)
                    .put("name", filter.name)
                    .put("questionRanges", encodeFilterRanges(filter.questionRanges))
                    .put("sessionIds", JSONArray().apply {
                        filter.sessionIds.sorted().forEach(::put)
                    })
                    .put("errorRanges", encodeFilterRanges(filter.errorRanges))
                    .put("passiveErrorRanges", encodeFilterRanges(filter.passiveErrorRanges)),
            )
        }
    }.toString()

internal fun decodeTestFilters(json: String?): List<TestFilter> {
    if (json.isNullOrBlank()) return emptyList()
    val array = JSONArray(json)
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val sessionIds = item.optJSONArray("sessionIds") ?: JSONArray()
            add(
                TestFilter(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    questionRanges = decodeFilterRanges(item.optJSONArray("questionRanges")),
                    sessionIds = buildSet {
                        for (sessionIndex in 0 until sessionIds.length()) {
                            add(sessionIds.getLong(sessionIndex))
                        }
                    },
                    errorRanges = decodeFilterRanges(item.optJSONArray("errorRanges")),
                    passiveErrorRanges = decodeFilterRanges(item.optJSONArray("passiveErrorRanges")),
                ),
            )
        }
    }
}

private fun encodeFilterRanges(ranges: List<TestFilterRange>): JSONArray =
    JSONArray().apply {
        ranges.filterNot(TestFilterRange::isEmpty).forEach { range ->
            put(
                JSONObject()
                    .put("lowerBound", range.lowerBound)
                    .put("upperBound", range.upperBound),
            )
        }
    }

private fun decodeFilterRanges(array: JSONArray?): List<TestFilterRange> {
    if (array == null) return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            add(
                TestFilterRange(
                    lowerBound = item.optLongOrNull("lowerBound"),
                    upperBound = item.optLongOrNull("upperBound"),
                ),
            )
        }
    }
}

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (isNull(key)) null else getLong(key)
