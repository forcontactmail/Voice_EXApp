package com.voiceex.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import kotlin.math.roundToInt

data class PracticeSessionHistory(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long,
    val durationSeconds: Long,
    val correctCount: Int,
    val firstTryCount: Int,
    val retryCount: Int,
) {
    val firstTryPercentage: Int
        get() = if (correctCount == 0) 0 else (firstTryCount * 100f / correctCount).roundToInt()
}

data class SessionQuestionDetail(
    val id: Long,
    val text: String,
    val cefr: String,
    val tipsCount: Int,
)

data class HierarchyNode(
    val id: Long? = null,
    val parentId: Long? = null,
    val name: String,
    val assetPath: String = name,
    val isFile: Boolean = false,
    val children: List<HierarchyNode> = emptyList(),
    val selected: Boolean = false,
    val indeterminate: Boolean = false,
)

class PracticeDatabase(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE HIERARHY (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                PARENT_ID INTEGER REFERENCES HIERARHY(ID) ON DELETE CASCADE,
                NAME TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE QUESTIONS (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                QTEXT TEXT NOT NULL,
                TRANSLATION TEXT NOT NULL,
                ACCEPTED_TRANSLATIONS TEXT NOT NULL,
                CEFR TEXT NOT NULL CHECK (CEFR IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
                IS_WORD BOOLEAN NOT NULL DEFAULT 0 CHECK (IS_WORD IN (0, 1)),
                HIERARHY_ID INTEGER REFERENCES HIERARHY(ID),
                ACTIVE INTEGER NOT NULL DEFAULT 1,
                FREQUENCY INTEGER NOT NULL DEFAULT 0,
                ERROR_COUNT INTEGER NOT NULL DEFAULT $UNANSWERED_ERROR_COUNT,
                ERROR_COUNT_PASSIVE INTEGER NOT NULL DEFAULT $UNANSWERED_ERROR_COUNT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE SESSIONS (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                STARTED_AT INTEGER NOT NULL,
                ENDED_AT INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE SESSION_QUESTIONS (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                SESSION_ID INTEGER NOT NULL REFERENCES SESSIONS(ID) ON DELETE CASCADE,
                QUESTION_ID INTEGER NOT NULL REFERENCES QUESTIONS(ID),
                TIPS_COUNT INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            val columns = mutableSetOf<String>()
            db.rawQuery("PRAGMA table_info(SESSION_QUESTIONS)", null).use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) columns += cursor.getString(nameIndex)
            }
            if ("TIPS_CONT" in columns && "TIPS_COUNT" !in columns) {
                db.execSQL("ALTER TABLE SESSION_QUESTIONS ADD COLUMN TIPS_COUNT INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE SESSION_QUESTIONS SET TIPS_COUNT = TIPS_CONT")
            }
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE QUESTIONS ADD COLUMN WORD BOOLEAN NOT NULL DEFAULT 0 CHECK (WORD IN (0, 1))")
        }
        if (oldVersion < 4) {
            migrateWordColumn(db)
        }
        if (oldVersion < 5) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS HIERARHY (
                    ID INTEGER PRIMARY KEY AUTOINCREMENT,
                    PARENT_ID INTEGER REFERENCES HIERARHY(ID) ON DELETE CASCADE,
                    NAME TEXT NOT NULL
                )
                """.trimIndent(),
            )
            val hasHierarchyId = db.rawQuery("PRAGMA table_info(QUESTIONS)", null).use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(cursor.getColumnIndexOrThrow("name")) == "HIERARHY_ID") return@use true
                }
                false
            }
            if (!hasHierarchyId) {
                db.execSQL("ALTER TABLE QUESTIONS ADD COLUMN HIERARHY_ID INTEGER REFERENCES HIERARHY(ID)")
            }
        }
        if (oldVersion < 6) {
            migrateFrequencyAndSessionQuestions(db)
        }
        if (oldVersion < 7) {
            db.execSQL(
                "ALTER TABLE QUESTIONS ADD COLUMN ERROR_COUNT_PASSIVE INTEGER NOT NULL DEFAULT $UNANSWERED_ERROR_COUNT",
            )
        }
        if (oldVersion < 8) {
            db.execSQL(
                """
                UPDATE QUESTIONS
                SET ERROR_COUNT = $UNANSWERED_ERROR_COUNT,
                    ERROR_COUNT_PASSIVE = $UNANSWERED_ERROR_COUNT
                WHERE NOT EXISTS (
                    SELECT 1 FROM SESSION_QUESTIONS
                    WHERE SESSION_QUESTIONS.QUESTION_ID = QUESTIONS.ID
                )
                """.trimIndent(),
            )
        }
    }

    fun createIndexesAfterDictionaryImport() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS INDEX_SESSION_QUESTIONS_SESSION ON SESSION_QUESTIONS(SESSION_ID)")
            db.execSQL("CREATE INDEX IF NOT EXISTS INDEX_QUESTIONS_ACTIVE ON QUESTIONS(ACTIVE, ID)")
            db.execSQL("CREATE INDEX IF NOT EXISTS INDEX_QUESTIONS_TEXT ON QUESTIONS(QTEXT)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun checkpoint() {
        writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { cursor ->
            cursor.moveToFirst()
        }
    }

    fun replaceActiveQuestions(phrases: List<Phrase>): List<Phrase> {
        val db = writableDatabase
        val result = mutableListOf<Phrase>()
        db.beginTransaction()
        try {
            val wordValue = if (phrases.firstOrNull()?.isWord == true) 1 else 0
            db.execSQL("UPDATE QUESTIONS SET ACTIVE = 0 WHERE IS_WORD = ?", arrayOf(wordValue))
            for (phrase in phrases) {
                val existing = findQuestion(db, phrase.prompt, phrase.isWord)
                val cefr = if (phrase.isWord) phrase.cefr else existing?.cefr ?: phrase.cefr
                val values = ContentValues().apply {
                    put("QTEXT", phrase.prompt)
                    put("TRANSLATION", phrase.translation)
                    put("ACCEPTED_TRANSLATIONS", encodeTranslations(phrase.acceptedTranslations))
                    put("CEFR", cefr)
                    put("IS_WORD", if (phrase.isWord) 1 else 0)
                    put("ACTIVE", 1)
                    put("FREQUENCY", phrase.frequency)
                }
                val question = if (existing == null) {
                    val id = db.insertOrThrow("QUESTIONS", null, values)
                    phrase.copy(questionId = id, cefr = cefr)
                } else {
                    db.update("QUESTIONS", values, "ID = ?", arrayOf(existing.questionId.toString()))
                    phrase.copy(questionId = existing.questionId, cefr = cefr)
                }
                result += question
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return result
    }

    fun addQuestion(
        prompt: String,
        translation: String,
        cefr: String,
        isWord: Boolean,
        hierarchyId: Long? = null,
        frequency: Int = 0,
        acceptedTranslations: List<String> = listOf(translation),
        active: Boolean = true,
        errorCount: Int = UNANSWERED_ERROR_COUNT,
        passiveErrorCount: Int = UNANSWERED_ERROR_COUNT,
    ): Long {
        require(prompt.isNotBlank()) { "Question text cannot be empty." }
        require(translation.isNotBlank()) { "Translation cannot be empty." }
        require(cefr in CefrEstimator.levels) { "Invalid CEFR level." }
        require(frequency >= 0) { "Frequency cannot be negative." }
        require(acceptedTranslations.isNotEmpty() && acceptedTranslations.all(String::isNotBlank)) {
            "At least one accepted translation is required."
        }
        require(errorCount in 0..UNANSWERED_ERROR_COUNT) { "Invalid active error count." }
        require(passiveErrorCount in 0..UNANSWERED_ERROR_COUNT) { "Invalid passive error count." }
        val values = ContentValues().apply {
            put("QTEXT", prompt.trim())
            put("TRANSLATION", translation.trim())
            put("ACCEPTED_TRANSLATIONS", encodeTranslations(acceptedTranslations.map(String::trim)))
            put("CEFR", cefr)
            put("IS_WORD", if (isWord) 1 else 0)
            put("HIERARHY_ID", hierarchyId)
            put("ACTIVE", if (active) 1 else 0)
            put("FREQUENCY", frequency)
            put("ERROR_COUNT", errorCount)
            put("ERROR_COUNT_PASSIVE", passiveErrorCount)
        }
        return writableDatabase.insertOrThrow("QUESTIONS", null, values)
    }

    fun updateQuestion(
        questionId: Long,
        prompt: String,
        translation: String,
        acceptedTranslations: List<String>,
        cefr: String,
        isWord: Boolean,
        hierarchyId: Long? = null,
        active: Boolean,
        frequency: Int = 0,
        errorCount: Int,
        passiveErrorCount: Int,
    ): Boolean {
        require(prompt.isNotBlank()) { "Question text cannot be empty." }
        require(translation.isNotBlank()) { "Translation cannot be empty." }
        require(cefr in CefrEstimator.levels) { "Invalid CEFR level." }
        require(frequency >= 0) { "Frequency cannot be negative." }
        require(acceptedTranslations.isNotEmpty() && acceptedTranslations.all(String::isNotBlank)) {
            "At least one accepted translation is required."
        }
        require(errorCount in 0..UNANSWERED_ERROR_COUNT) { "Invalid active error count." }
        require(passiveErrorCount in 0..UNANSWERED_ERROR_COUNT) { "Invalid passive error count." }
        val db = writableDatabase
        val values = ContentValues().apply {
            put("QTEXT", prompt.trim())
            put("TRANSLATION", translation.trim())
            put("ACCEPTED_TRANSLATIONS", encodeTranslations(acceptedTranslations.map(String::trim)))
            put("CEFR", cefr)
            put("IS_WORD", if (isWord) 1 else 0)
            put("HIERARHY_ID", hierarchyId)
            put("ACTIVE", if (active) 1 else 0)
            put("FREQUENCY", frequency)
            put("ERROR_COUNT", errorCount)
            put("ERROR_COUNT_PASSIVE", passiveErrorCount)
        }
        return db.update("QUESTIONS", values, "ID = ?", arrayOf(questionId.toString())) == 1
    }

    fun syncHierarchyTree(nodes: List<HierarchyNode>): List<HierarchyNode> {
        val db = writableDatabase
        fun syncNode(node: HierarchyNode, parentId: Long?): HierarchyNode {
            val selection = if (parentId == null) {
                "PARENT_ID IS NULL AND NAME = ?"
            } else {
                "PARENT_ID = ? AND NAME = ?"
            }
            val args = if (parentId == null) {
                arrayOf(node.name)
            } else {
                arrayOf(parentId.toString(), node.name)
            }
            val existingId = db.query(
                "HIERARHY",
                arrayOf("ID"),
                selection,
                args,
                null,
                null,
                null,
                "1",
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
            val id = existingId ?: db.insertOrThrow(
                "HIERARHY",
                null,
                ContentValues().apply {
                    put("PARENT_ID", parentId)
                    put("NAME", node.name)
                },
            )
            return node.copy(
                id = id,
                parentId = parentId,
                children = node.children.map { syncNode(it, id) },
            )
        }

        db.beginTransaction()
        try {
            db.execSQL("UPDATE QUESTIONS SET ACTIVE = 0 WHERE HIERARHY_ID IS NULL")
            val synced = nodes.map { syncNode(it, null) }
            val retainedIds = mutableSetOf<Long>()
            fun collectIds(items: List<HierarchyNode>) {
                items.forEach { node ->
                    node.id?.let(retainedIds::add)
                    collectIds(node.children)
                }
            }
            collectIds(synced)
            val staleIds = mutableListOf<Long>()
            db.query("HIERARHY", arrayOf("ID"), null, null, null, null, "ID DESC").use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    if (id !in retainedIds) staleIds += id
                }
            }
            staleIds.forEach { id ->
                db.execSQL(
                    "UPDATE QUESTIONS SET ACTIVE = 0, HIERARHY_ID = NULL WHERE HIERARHY_ID = ?",
                    arrayOf(id),
                )
                db.delete("HIERARHY", "ID = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
            return synced
        } finally {
            db.endTransaction()
        }
    }

    internal fun loadQuestionIdsForHierarchies(
        hierarchyIds: List<Long>,
        passiveHierarchyIds: List<Long> = emptyList(),
        testFilter: TestFilter? = null,
    ): List<Long> {
        if (hierarchyIds.isEmpty()) return emptyList()
        val placeholders = hierarchyIds.joinToString(",") { "?" }
        val passiveIds = passiveHierarchyIds.filter { it in hierarchyIds }.distinct()
        val errorOrder = if (passiveIds.isEmpty()) {
            "CASE WHEN ERROR_COUNT = $UNANSWERED_ERROR_COUNT THEN 0 ELSE ERROR_COUNT END"
        } else {
            val passivePlaceholders = passiveIds.joinToString(",") { "?" }
            """
            CASE WHEN HIERARHY_ID IN ($passivePlaceholders)
                THEN CASE WHEN ERROR_COUNT_PASSIVE = $UNANSWERED_ERROR_COUNT THEN 0 ELSE ERROR_COUNT_PASSIVE END
                ELSE CASE WHEN ERROR_COUNT = $UNANSWERED_ERROR_COUNT THEN 0 ELSE ERROR_COUNT END
            END
            """.trimIndent()
        }
        val arguments = hierarchyIds.map(Long::toString) + passiveIds.map(Long::toString)
        val candidates = readableDatabase.rawQuery(
            """
            SELECT ID, ERROR_COUNT, ERROR_COUNT_PASSIVE FROM QUESTIONS
            WHERE ACTIVE = 1 AND HIERARHY_ID IN ($placeholders)
            ORDER BY $errorOrder DESC, FREQUENCY DESC, ID ASC
            """.trimIndent(),
            arguments.toTypedArray(),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(Triple(cursor.getLong(0), cursor.getInt(1), cursor.getInt(2)))
                }
            }
        }
        if (testFilter == null) return candidates.map { it.first }
        val questionIdsFromSessions = if (testFilter.sessionIds.isEmpty()) {
            emptySet()
        } else {
            val sessionPlaceholders = testFilter.sessionIds.joinToString(",") { "?" }
            readableDatabase.rawQuery(
                """
                SELECT DISTINCT SQ.QUESTION_ID
                FROM SESSION_QUESTIONS SQ
                JOIN QUESTIONS Q ON Q.ID = SQ.QUESTION_ID
                WHERE SQ.SESSION_ID IN ($sessionPlaceholders)
                    AND Q.HIERARHY_ID IN ($placeholders)
                """.trimIndent(),
                (testFilter.sessionIds.sorted().map(Long::toString) + hierarchyIds.map(Long::toString)).toTypedArray(),
            ).use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getLong(0))
                }
            }
        }
        return candidates.filter { (questionId, errorCount, passiveErrorCount) ->
            testFilter.matches(questionId, errorCount, passiveErrorCount, questionIdsFromSessions)
        }.map { it.first }
    }

    internal fun loadTestFilterSessions(hierarchyIds: List<Long>): List<TestFilterSession> {
        if (hierarchyIds.isEmpty()) return emptyList()
        val placeholders = hierarchyIds.joinToString(",") { "?" }
        return readableDatabase.rawQuery(
            """
            SELECT S.ID, S.STARTED_AT, COUNT(DISTINCT SQ.QUESTION_ID)
            FROM SESSIONS S
            JOIN SESSION_QUESTIONS SQ ON SQ.SESSION_ID = S.ID
            JOIN QUESTIONS Q ON Q.ID = SQ.QUESTION_ID
            WHERE S.ENDED_AT IS NOT NULL AND Q.HIERARHY_ID IN ($placeholders)
            GROUP BY S.ID
            ORDER BY S.STARTED_AT DESC
            """.trimIndent(),
            hierarchyIds.map(Long::toString).toTypedArray(),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        TestFilterSession(
                            id = cursor.getLong(0),
                            startedAt = cursor.getLong(1),
                            questionCount = cursor.getInt(2),
                        ),
                    )
                }
            }
        }
    }

    fun loadQuestionIdsForHierarchy(hierarchyId: Long, passive: Boolean = false): List<Long> =
        loadQuestionIdsForHierarchies(
            hierarchyIds = listOf(hierarchyId),
            passiveHierarchyIds = if (passive) listOf(hierarchyId) else emptyList(),
        )

    fun loadEditableQuestionIdsForHierarchy(hierarchyId: Long): List<Long> =
        readableDatabase.query(
            "QUESTIONS",
            arrayOf("ID"),
            "HIERARHY_ID = ?",
            arrayOf(hierarchyId.toString()),
            null,
            null,
            "ID",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getLong(0))
            }
        }

    fun loadQuestion(questionId: Long): Phrase? =
        readableDatabase.query(
            "QUESTIONS",
            arrayOf(
                "ID", "QTEXT", "TRANSLATION", "ACCEPTED_TRANSLATIONS", "CEFR",
                "IS_WORD", "HIERARHY_ID", "ACTIVE", "FREQUENCY", "ERROR_COUNT", "ERROR_COUNT_PASSIVE",
            ),
            "ID = ?",
            arrayOf(questionId.toString()),
            null,
            null,
            null,
            "1",
        ).use { cursor ->
            if (!cursor.moveToFirst()) {
                null
            } else {
                Phrase(
                    prompt = cursor.getString(1),
                    translation = cursor.getString(2),
                    acceptedTranslations = decodeTranslations(cursor.getString(3)),
                    questionId = cursor.getLong(0),
                    cefr = cursor.getString(4),
                    isWord = cursor.getInt(5) != 0,
                    hierarchyId = cursor.getLong(6).takeUnless { cursor.isNull(6) },
                    active = cursor.getInt(7) != 0,
                    frequency = cursor.getInt(8),
                    errorCount = cursor.getInt(9),
                    passiveErrorCount = cursor.getInt(10),
                )
            }
        }

    fun countQuestionsForHierarchy(hierarchyId: Long): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM QUESTIONS WHERE ACTIVE = 1 AND HIERARHY_ID = ?",
            arrayOf(hierarchyId.toString()),
        ).use { cursor ->
            check(cursor.moveToFirst()) { "Could not count questions for hierarchy $hierarchyId." }
            cursor.getInt(0)
        }

    fun countEntriesMeetingConfidence(
        hierarchyId: Long,
        passive: Boolean,
        words: Boolean,
        confidence: Int,
    ): Int {
        require(confidence in -10..10) { "Confidence must be between -10 and 10." }
        val errorColumn = if (passive) "ERROR_COUNT_PASSIVE" else "ERROR_COUNT"
        val wordFilter = if (words) "IS_WORD = 1" else "IS_WORD = 0"
        return readableDatabase.rawQuery(
            """
            SELECT COUNT(*) FROM QUESTIONS
            WHERE ACTIVE = 1 AND $wordFilter AND HIERARHY_ID = ?
                AND $errorColumn < ?
            """.trimIndent(),
            arrayOf(hierarchyId.toString(), confidence.toString()),
        ).use { cursor ->
            check(cursor.moveToFirst()) { "Could not count report words for dictionary $hierarchyId." }
            cursor.getInt(0)
        }
    }

    fun hasQuestionsForHierarchy(hierarchyId: Long): Boolean =
        readableDatabase.query(
            "QUESTIONS",
            arrayOf("ID"),
            "HIERARHY_ID = ?",
            arrayOf(hierarchyId.toString()),
            null,
            null,
            null,
            "1",
        ).use { it.moveToFirst() }

    fun deleteQuestionFromHierarchy(questionId: Long, hierarchyId: Long): Boolean =
        writableDatabase.update(
            "QUESTIONS",
            ContentValues().apply { put("ACTIVE", 0) },
            "ID = ? AND HIERARHY_ID = ? AND ACTIVE = 1",
            arrayOf(questionId.toString(), hierarchyId.toString()),
        ) == 1

    fun replaceQuestionsForHierarchy(
        hierarchyId: Long,
        questions: List<Phrase>,
        onProgress: (Float) -> Unit = {},
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val hasExistingQuestions = db.query(
                "QUESTIONS",
                arrayOf("ID"),
                "HIERARHY_ID = ?",
                arrayOf(hierarchyId.toString()),
                null,
                null,
                null,
                "1",
            ).use { it.moveToFirst() }
            db.execSQL("UPDATE QUESTIONS SET ACTIVE = 0 WHERE HIERARHY_ID = ?", arrayOf(hierarchyId))
            val insertedIds = mutableMapOf<Pair<String, Boolean>, Long>()
            val progressInterval = maxOf(1, questions.size / 100)
            questions.forEachIndexed { index, phrase ->
                val key = phrase.prompt to phrase.isWord
                val existing = if (hasExistingQuestions) {
                    db.query(
                        "QUESTIONS",
                        arrayOf("ID"),
                        "QTEXT = ? AND IS_WORD = ? AND HIERARHY_ID = ?",
                        arrayOf(phrase.prompt, if (phrase.isWord) "1" else "0", hierarchyId.toString()),
                        null,
                        null,
                        "ID",
                        "1",
                    ).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getLong(0) else null
                    }
                } else {
                    insertedIds[key]
                }
                val values = ContentValues().apply {
                    put("QTEXT", phrase.prompt)
                    put("TRANSLATION", phrase.translation)
                    put("ACCEPTED_TRANSLATIONS", encodeTranslations(phrase.acceptedTranslations))
                    put("CEFR", phrase.cefr)
                    put("IS_WORD", if (phrase.isWord) 1 else 0)
                    put("HIERARHY_ID", hierarchyId)
                    put("ACTIVE", 1)
                    put("FREQUENCY", phrase.frequency)
                }
                if (existing == null) {
                    db.insertOrThrow("QUESTIONS", null, values).also { insertedId ->
                        if (!hasExistingQuestions) insertedIds[key] = insertedId
                    }
                } else {
                    db.update("QUESTIONS", values, "ID = ?", arrayOf(existing.toString()))
                }
                if ((index + 1) % progressInterval == 0 || index == questions.lastIndex) {
                    onProgress((index + 1).toFloat() / questions.size)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun startSession(startedAt: Long = System.currentTimeMillis()): Long {
        val values = ContentValues().apply { put("STARTED_AT", startedAt) }
        return writableDatabase.insertOrThrow("SESSIONS", null, values)
    }

    fun finishSession(sessionId: Long, endedAt: Long = System.currentTimeMillis()) {
        val values = ContentValues().apply { put("ENDED_AT", endedAt) }
        writableDatabase.update("SESSIONS", values, "ID = ? AND ENDED_AT IS NULL", arrayOf(sessionId.toString()))
    }

    fun finishOpenSessions(endedAt: Long = System.currentTimeMillis()) {
        val values = ContentValues().apply { put("ENDED_AT", endedAt) }
        writableDatabase.update("SESSIONS", values, "ENDED_AT IS NULL", null)
    }

    fun recordWrongAnswer(
        sessionId: Long,
        questionId: Long,
        sessionQuestionId: Long?,
        mistakeMultiplier: Int,
        passiveDirection: Boolean = false,
    ): Long {
        require(mistakeMultiplier in 0..10) { "Mistake multiplier must be between 0 and 10." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val rowId = if (sessionQuestionId != null) {
                db.execSQL(
                    "UPDATE SESSION_QUESTIONS SET TIPS_COUNT = TIPS_COUNT + 1 WHERE ID = ? AND SESSION_ID = ?",
                    arrayOf(sessionQuestionId, sessionId),
                )
                sessionQuestionId
            } else {
                val values = ContentValues().apply {
                    put("SESSION_ID", sessionId)
                    put("QUESTION_ID", questionId)
                    put("TIPS_COUNT", 1)
                }
                val insertedId = db.insertOrThrow("SESSION_QUESTIONS", null, values)
                val errorColumn = if (passiveDirection) "ERROR_COUNT_PASSIVE" else "ERROR_COUNT"
                val errorIncrement =
                    errorCountIncrementForMistake(mistakeMultiplier, firstWrongAttempt = true)
                db.execSQL(
                    """
                    UPDATE QUESTIONS
                    SET $errorColumn = CASE
                        WHEN $errorColumn = $UNANSWERED_ERROR_COUNT THEN ?
                        ELSE $errorColumn + ?
                    END
                    WHERE ID = ?
                    """.trimIndent(),
                    arrayOf<Any>(errorIncrement, errorIncrement, questionId),
                )
                insertedId
            }
            db.setTransactionSuccessful()
            return rowId
        } finally {
            db.endTransaction()
        }
    }

    fun recordCorrectAnswer(
        sessionId: Long,
        questionId: Long,
        sessionQuestionId: Long?,
        isWorkingOnMistakes: Boolean,
        passiveDirection: Boolean = false,
    ): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val rowId: Long
            val firstTry: Boolean
            if (sessionQuestionId != null) {
                rowId = sessionQuestionId
                firstTry = db.query(
                    "SESSION_QUESTIONS",
                    arrayOf("TIPS_COUNT"),
                    "ID = ? AND SESSION_ID = ? AND QUESTION_ID = ?",
                    arrayOf(sessionQuestionId.toString(), sessionId.toString(), questionId.toString()),
                    null,
                    null,
                    null,
                ).use { cursor ->
                    check(cursor.moveToFirst()) { "Session question $sessionQuestionId no longer exists." }
                    cursor.getInt(0) == 0
                }
            } else {
                rowId = db.insertOrThrow(
                    "SESSION_QUESTIONS",
                    null,
                    ContentValues().apply {
                        put("SESSION_ID", sessionId)
                        put("QUESTION_ID", questionId)
                        put("TIPS_COUNT", 0)
                    },
                )
                firstTry = true
            }
            val errorAdjustment = errorCountAdjustmentForCorrectAnswer(firstTry, isWorkingOnMistakes)
            val errorColumn = if (passiveDirection) "ERROR_COUNT_PASSIVE" else "ERROR_COUNT"
            db.execSQL(
                """
                UPDATE QUESTIONS
                SET $errorColumn = CASE
                    WHEN $errorColumn = $UNANSWERED_ERROR_COUNT THEN 0
                    ELSE $errorColumn
                END + ?
                WHERE ID = ?
                """.trimIndent(),
                arrayOf<Any>(errorAdjustment, questionId),
            )
            db.setTransactionSuccessful()
            return rowId
        } finally {
            db.endTransaction()
        }
    }

    fun countMistakenQuestions(sessionId: Long): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT QUESTION_ID) FROM SESSION_QUESTIONS WHERE SESSION_ID = ? AND TIPS_COUNT > 0",
            arrayOf(sessionId.toString()),
        ).use { cursor ->
            check(cursor.moveToFirst()) { "Could not count mistaken questions for session $sessionId." }
            cursor.getInt(0)
        }

    fun countAnsweredQuestions(sessionId: Long): Int =
        readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT QUESTION_ID) FROM SESSION_QUESTIONS WHERE SESSION_ID = ?",
            arrayOf(sessionId.toString()),
        ).use { cursor ->
            check(cursor.moveToFirst()) { "Could not count answered questions for session $sessionId." }
            cursor.getInt(0)
        }

    fun loadWorkOnMistakeQuestionIds(sessionId: Long): List<Long> {
        return readableDatabase.rawQuery(
            """
            SELECT QUESTION_ID
            FROM SESSION_QUESTIONS
            WHERE SESSION_ID = ? AND TIPS_COUNT > 0
            GROUP BY QUESTION_ID
            ORDER BY QUESTION_ID
            """.trimIndent(),
            arrayOf(sessionId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.getLong(0))
                }
            }
        }
    }

    fun loadHistory(): List<PracticeSessionHistory> {
        val sessions = mutableListOf<PracticeSessionHistory>()
        readableDatabase.rawQuery(
            """
            SELECT
                S.ID,
                S.STARTED_AT,
                S.ENDED_AT,
                MAX(0, (S.ENDED_AT - S.STARTED_AT) / 1000),
                COUNT(SQ.ID),
                SUM(CASE WHEN SQ.TIPS_COUNT = 0 THEN 1 ELSE 0 END),
                SUM(CASE WHEN SQ.TIPS_COUNT > 0 THEN 1 ELSE 0 END)
            FROM SESSIONS S
            LEFT JOIN SESSION_QUESTIONS SQ ON SQ.SESSION_ID = S.ID
            WHERE S.ENDED_AT IS NOT NULL
            GROUP BY S.ID
            ORDER BY S.STARTED_AT DESC
            """.trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                sessions += PracticeSessionHistory(
                    id = cursor.getLong(0),
                    startedAt = cursor.getLong(1),
                    endedAt = cursor.getLong(2),
                    durationSeconds = cursor.getLong(3),
                    correctCount = cursor.getInt(4),
                    firstTryCount = cursor.getInt(5),
                    retryCount = cursor.getInt(6),
                )
            }
        }
        return sessions
    }

    fun loadCorrectQuestionDetails(sessionId: Long, firstTry: Boolean): List<SessionQuestionDetail> {
        val details = mutableListOf<SessionQuestionDetail>()
        val tipsCondition = if (firstTry) "SQ.TIPS_COUNT = 0" else "SQ.TIPS_COUNT > 0"
        readableDatabase.rawQuery(
            """
            SELECT Q.ID, Q.QTEXT, Q.CEFR, SQ.TIPS_COUNT
            FROM SESSION_QUESTIONS SQ
            JOIN QUESTIONS Q ON Q.ID = SQ.QUESTION_ID
            WHERE SQ.SESSION_ID = ? AND $tipsCondition
            ORDER BY Q.ID
            """.trimIndent(),
            arrayOf(sessionId.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                details += SessionQuestionDetail(
                    id = cursor.getLong(0),
                    text = cursor.getString(1),
                    cefr = cursor.getString(2),
                    tipsCount = cursor.getInt(3),
                )
            }
        }
        return details
    }

    private fun findQuestion(db: SQLiteDatabase, text: String, isWord: Boolean): ExistingQuestion? =
        db.query(
            "QUESTIONS",
            arrayOf("ID", "CEFR"),
            "QTEXT = ? AND IS_WORD = ?",
            arrayOf(text, if (isWord) "1" else "0"),
            null,
            null,
            "ID",
            "1",
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                ExistingQuestion(cursor.getLong(0), cursor.getString(1))
            } else {
                null
            }
        }

    private fun encodeTranslations(translations: List<String>): String =
        JSONArray(translations).toString()

    private fun decodeTranslations(value: String): List<String> {
        val json = JSONArray(value)
        return List(json.length()) { index -> json.getString(index) }
    }

    private data class ExistingQuestion(val questionId: Long, val cefr: String)

    private fun migrateFrequencyAndSessionQuestions(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE QUESTIONS_NEW (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                QTEXT TEXT NOT NULL,
                TRANSLATION TEXT NOT NULL,
                ACCEPTED_TRANSLATIONS TEXT NOT NULL,
                CEFR TEXT NOT NULL CHECK (CEFR IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
                IS_WORD BOOLEAN NOT NULL DEFAULT 0 CHECK (IS_WORD IN (0, 1)),
                HIERARHY_ID INTEGER REFERENCES HIERARHY(ID),
                ACTIVE INTEGER NOT NULL DEFAULT 1,
                FREQUENCY INTEGER NOT NULL DEFAULT 0,
                ERROR_COUNT INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO QUESTIONS_NEW (
                ID, QTEXT, TRANSLATION, ACCEPTED_TRANSLATIONS, CEFR, IS_WORD, HIERARHY_ID, ACTIVE
            )
            SELECT ID, QTEXT, TRANSLATION, ACCEPTED_TRANSLATIONS, CEFR, IS_WORD, HIERARHY_ID, ACTIVE
            FROM QUESTIONS
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE SESSION_QUESTIONS_NEW (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                SESSION_ID INTEGER NOT NULL REFERENCES SESSIONS(ID) ON DELETE CASCADE,
                QUESTION_ID INTEGER NOT NULL REFERENCES QUESTIONS_NEW(ID),
                TIPS_COUNT INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO SESSION_QUESTIONS_NEW (ID, SESSION_ID, QUESTION_ID, TIPS_COUNT)
            SELECT ID, SESSION_ID, QUESTION_ID, TIPS_COUNT
            FROM SESSION_QUESTIONS
            WHERE SKIPPED = 0 OR TIPS_COUNT > 0
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE SESSION_QUESTIONS")
        db.execSQL("DROP TABLE QUESTIONS")
        db.execSQL("ALTER TABLE QUESTIONS_NEW RENAME TO QUESTIONS")
        db.execSQL("ALTER TABLE SESSION_QUESTIONS_NEW RENAME TO SESSION_QUESTIONS")
    }

    private fun migrateWordColumn(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE QUESTIONS_NEW (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                QTEXT TEXT NOT NULL,
                TRANSLATION TEXT NOT NULL,
                ACCEPTED_TRANSLATIONS TEXT NOT NULL,
                CEFR TEXT NOT NULL CHECK (CEFR IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
                IS_WORD BOOLEAN NOT NULL DEFAULT 0 CHECK (IS_WORD IN (0, 1)),
                ACTIVE INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO QUESTIONS_NEW (ID, QTEXT, TRANSLATION, ACCEPTED_TRANSLATIONS, CEFR, IS_WORD, ACTIVE)
            SELECT ID, QTEXT, TRANSLATION, ACCEPTED_TRANSLATIONS, CEFR, WORD, ACTIVE
            FROM QUESTIONS
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE SESSION_QUESTIONS_NEW (
                ID INTEGER PRIMARY KEY AUTOINCREMENT,
                SESSION_ID INTEGER NOT NULL REFERENCES SESSIONS(ID) ON DELETE CASCADE,
                QUESTION_ID INTEGER NOT NULL REFERENCES QUESTIONS_NEW(ID),
                TIPS_COUNT INTEGER NOT NULL DEFAULT 0,
                ANSWERED_CORRECTLY INTEGER NOT NULL DEFAULT 0,
                FIRST_TRY INTEGER NOT NULL DEFAULT 0,
                SKIPPED INTEGER NOT NULL DEFAULT 0,
                UNIQUE (SESSION_ID, QUESTION_ID)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO SESSION_QUESTIONS_NEW (
                ID, SESSION_ID, QUESTION_ID, TIPS_COUNT, ANSWERED_CORRECTLY, FIRST_TRY, SKIPPED
            )
            SELECT ID, SESSION_ID, QUESTION_ID, TIPS_COUNT, ANSWERED_CORRECTLY, FIRST_TRY, SKIPPED
            FROM SESSION_QUESTIONS
            """.trimIndent(),
        )
        db.execSQL("DROP TABLE SESSION_QUESTIONS")
        db.execSQL("DROP TABLE QUESTIONS")
        db.execSQL("ALTER TABLE QUESTIONS_NEW RENAME TO QUESTIONS")
        db.execSQL("ALTER TABLE SESSION_QUESTIONS_NEW RENAME TO SESSION_QUESTIONS")
    }

    companion object {
        private const val DATABASE_NAME = "voice_practice.db"
        const val UNANSWERED_ERROR_COUNT = 999_999_999
        private const val DATABASE_VERSION = 8
    }
}
