package com.autocharge.app.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.autocharge.app.domain.ActionType
import com.autocharge.app.domain.FailureCode
import com.autocharge.app.domain.OutcomeType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ActionLogRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: ActionLogRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ActionLogRepository(db.actionLogDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `empty repository has zero rows and null latest`() = runTest {
        assertEquals(0, repo.count())
        repo.latest.test {
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `record persists a success event`() = runTest {
        repo.record(
            timestampMs = 1_000L,
            action = ActionType.START,
            triggerPct = 19,
            outcome = OutcomeType.SUCCESS,
        )
        assertEquals(1, repo.count())
        repo.latest.test {
            val item = awaitItem()
            assertNotNull(item)
            assertEquals(ActionType.START, item!!.action)
            assertEquals(19, item.triggerPct)
            assertEquals(OutcomeType.SUCCESS, item.outcome)
            assertNull(item.failureCode)
            assertNull(item.httpStatus)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `record persists a failure event with code and status`() = runTest {
        repo.record(
            timestampMs = 2_000L,
            action = ActionType.STOP,
            triggerPct = 81,
            outcome = OutcomeType.FAILURE,
            failureCode = FailureCode.UNAUTHORIZED,
            httpStatus = 401,
        )
        repo.latest.test {
            val item = awaitItem()!!
            assertEquals(ActionType.STOP, item.action)
            assertEquals(OutcomeType.FAILURE, item.outcome)
            assertEquals(FailureCode.UNAUTHORIZED, item.failureCode)
            assertEquals(401, item.httpStatus)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `repository caps stored rows at MAX_ROWS via insertAndPrune`() = runTest {
        val toInsert = ActionLogDao.MAX_ROWS + 25
        repeat(toInsert) { i ->
            repo.record(
                timestampMs = i.toLong(),
                action = if (i % 2 == 0) ActionType.START else ActionType.STOP,
                triggerPct = 50,
                outcome = OutcomeType.SUCCESS,
            )
        }
        assertEquals(ActionLogDao.MAX_ROWS, repo.count())
    }

    @Test
    fun `events flow emits newest-first ordering`() = runTest {
        repo.record(1_000L, ActionType.START, 19, OutcomeType.SUCCESS)
        repo.record(2_000L, ActionType.STOP, 81, OutcomeType.SUCCESS)
        repo.events.test {
            val items = awaitItem()
            assertEquals(2, items.size)
            assertEquals(2_000L, items.first().timestampMs)
            assertEquals(1_000L, items.last().timestampMs)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
