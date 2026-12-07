package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class TodayCountsQueryTest {
    private lateinit var connection: Connection
    private val zone: ZoneId = ZoneId.systemDefault()
    private val day: LocalDate = LocalDate.of(2026, 11, 28)

    private fun at(hour: Int): Long = ZonedDateTime.of(day.atTime(hour, 0), zone).toInstant().toEpochMilli()

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        connection.createStatement().use { statement ->
            statement.execute("CREATE TABLE review_log(id INTEGER PRIMARY KEY, bank_id INTEGER, lexicon_id INTEGER, prev_state INTEGER, at INTEGER)")
            statement.execute("CREATE TABLE lexicon(id INTEGER PRIMARY KEY, tier INTEGER)")
            statement.execute("INSERT INTO lexicon(id,tier) VALUES(1,1),(2,2),(3,1),(4,2)")
            statement.execute(
                "INSERT INTO review_log(id,bank_id,lexicon_id,prev_state,at) VALUES" +
                    "(1,1,1,0,${at(9)}),(2,1,2,2,${at(10)})," +
                    "(3,1,3,0,${at(18)}),(4,1,4,2,${at(19)})"
            )
        }
    }

    @After fun close() { connection.close() }

    private fun counts(coreOnly: Boolean, bounded: Boolean = true): Pair<Int, Int> {
        val sql = TodayCountsQuery.sql(coreOnly).let { if (bounded) it else it.replace(" AND r.at<=?", "") }
        val args = TodayCountsQuery.args(1L, 0, at(12)).let { if (bounded) it else it.dropLast(1).toTypedArray() }
        return connection.prepareStatement(sql).use { query ->
            args.forEachIndexed { index, value -> query.setString(index + 1, value) }
            query.executeQuery().use { row ->
                check(row.next())
                row.getInt(1) to row.getInt(2)
            }
        }
    }

    @Test fun futureReviewRowsStayOutsideTodaysCounts() {
        assertEquals(1 to 1, counts(coreOnly = false))
        assertEquals(1 to 0, counts(coreOnly = true))
        assertEquals(2 to 2, counts(coreOnly = false, bounded = false))
        assertEquals(2 to 0, counts(coreOnly = true, bounded = false))
    }
}
