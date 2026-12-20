package com.lcpatch

import org.junit.Assert.*
import org.junit.Test

class GameTaskHandoffTest {
    private val patch = LiveTask(12, "abc", 411)
    private val game = LiveTask(57, "def", 422)
    private val atPatch = TaskSnapshot(patch, game, patch, game)
    private val atGame = TaskSnapshot(patch, game, game, patch)
    private var state = atPatch
    private var unlocked = true
    private val moves = mutableListOf<Int>()
    private val handoff = GameTaskHandoff({ state }, { unlocked }, { moves.add(it) }, {})

    private val dump = """
        * Hist  #0: ActivityRecord{def u0 com.ProjectMoon.LimbusCompany/.LimbusCompanyActivity t57}
          app=ProcessRecord{e5 422:com.ProjectMoon.LimbusCompany/u0a12}
          state=RESUMED delayedResume=false finishing=false
        * Hist  #0: ActivityRecord{abc u0 com.lcpatch/.MainActivity t12}
          app=ProcessRecord{a6 411:com.lcpatch/u0a11}
          state=STOPPED delayedResume=false finishing=false
        mCurrentFocus=Window{d7 u0 com.ProjectMoon.LimbusCompany/com.ProjectMoon.LimbusCompany.LimbusCompanyActivity}
        mFocusedApp=ActivityRecord{def u0 com.ProjectMoon.LimbusCompany/.LimbusCompanyActivity t57}
    """.trimIndent()

    @Test fun onlyJapaneseOnSupportedAndroidUsesTaskHandoff() {
        assertFalse(automaticHandoff("jp", 28))
        assertFalse(automaticHandoff("jp", 29))
        assertTrue(automaticHandoff("jp", 30))
        assertTrue(automaticHandoff("jp", 35))
        assertFalse(automaticHandoff("kr", 35))
    }

    @Test fun requiresLiveExactActivitiesAndMatchingFocusForThisUser() {
        assertEquals(atGame, taskSnapshot(dump, 0))
        assertNull(taskSnapshot(dump, 10).focused)
        assertNull(taskSnapshot(dump.replace("Window{d7 u0", "Window{d7 u10"), 0).focused)
        assertNull(taskSnapshot(dump.replace("mCurrentFocus=Window", "mCurrentFocus=null"), 0).focused)
        assertNull(taskSnapshot("mCurrentFocus=null\n$dump", 0).focused)
        assertNull(taskSnapshot(dump.replace(".LimbusCompanyActivity", ".LimbusCompanyActivityOther"), 0).focused)
        assertNull(taskSnapshot(dump.replace("app=ProcessRecord{e5", "app=null"), 0).focused)
        assertNull(taskSnapshot(dump.replace("mFocusedApp=ActivityRecord{def", "mFocusedApp=ActivityRecord{aaa"), 0).focused)
        assertNull(taskSnapshot("* Hist #1: ActivityRecord{ee u0 other/.Overlay t57}\n$dump", 0).game)
        assertNull(taskSnapshot(dump.replace("finishing=false", "finishing=true"), 0).focused)
        assertNull(taskSnapshot(dump.replace("RESUMED", "PAUSED"), 0).focused)
        assertEquals(patch, taskSnapshot(dump.replace("STOPPED", "PAUSED"), 0).paused)
        assertNull(taskSnapshot(dump.replace("STOPPED", "PAUSING"), 0).paused)
        assertNull(taskSnapshot(dump.replace("state=STOPPED", "unknown"), 0).paused)
    }

    @Test fun coldLaunchWaitsForFocusWithoutLaunchingAgain() {
        var starts = 0
        val session = GameTaskHandoff({ state }, { unlocked }, { moves.add(it) }, { state = atGame })
        assertTrue(session.launch { starts++; state = atGame.copy(focused = null); true })
        assertEquals(1, starts)
        assertTrue(moves.isEmpty())
    }

    @Test fun lockFailedLaunchAndMissingFocusCannotStartHandoff() {
        unlocked = false
        assertThrows(IllegalStateException::class.java) { handoff.launch { fail("locked"); true } }
        unlocked = true
        assertFalse(handoff.launch { false })
        assertThrows(IllegalStateException::class.java) { handoff.launch { true } }
        assertTrue(moves.isEmpty())
    }

    @Test fun anotherGameSessionDuringDownloadIsNotTheLaunchedOne() {
        assertTrue(handoff.launch { state = atGame; true })
        for (other in listOf(game.copy(id = 58), game.copy(record = "bee"), game.copy(pid = 888))) {
            state = atGame.copy(game = other, focused = other)
            assertThrows(IllegalStateException::class.java) { handoff.parkGame() }
        }
        assertTrue(moves.isEmpty())
    }

    @Test fun ignoredReturnIsReportedWithoutRetryingTheMove() {
        assertTrue(handoff.launch { state = atGame; true })
        handoff.parkGame()
        state = atPatch
        handoff.checkParked()
        assertThrows(IllegalStateException::class.java) { handoff.returnToGame() }
        assertEquals(listOf(12, 57), moves) // shell ignored the return; no retry
    }

    @Test fun verifiesSuccessfulReturnToOriginalActivity() {
        val session = GameTaskHandoff({ state }, { unlocked }, {
            moves.add(it)
            state = if (it == patch.id) atPatch else atGame
        }, {})
        assertTrue(session.launch { state = atGame; true })
        session.parkGame()
        session.checkParked()
        session.returnToGame()
        assertEquals(listOf(12, 57), moves)
        assertEquals(game, state.focused)
    }

    @Test fun userSwitchLockOrDeadTaskCancelsBeforeMoving() {
        assertTrue(handoff.launch { state = atGame; true })
        for (other in listOf(atGame.copy(focused = null), atGame.copy(patch = null), atGame.copy(paused = null), atPatch)) {
            state = other
            assertThrows(IllegalStateException::class.java) { handoff.parkGame() }
        }
        state = atGame
        unlocked = false
        assertThrows(IllegalStateException::class.java) { handoff.parkGame() }
        assertTrue(moves.isEmpty())
    }

    @Test fun focusLossLockOrReplacementDuringWriteNeverStealsFocus() {
        assertTrue(handoff.launch { state = atGame; true })
        handoff.parkGame()
        assertThrows(IllegalStateException::class.java) { handoff.checkParked() }
        state = atPatch.copy(paused = null) // multi-resume in split screen
        assertThrows(IllegalStateException::class.java) { handoff.checkParked() }
        assertThrows(IllegalStateException::class.java) { handoff.returnToGame() }
        for (other in listOf(atGame, atPatch.copy(focused = null), atPatch.copy(game = null),
            atPatch.copy(game = game.copy(pid = 901)), atPatch.copy(game = game.copy(record = "efd")))) {
            state = other
            assertThrows(IllegalStateException::class.java) { handoff.returnToGame() }
        }
        state = atPatch
        unlocked = false
        assertThrows(IllegalStateException::class.java) { handoff.returnToGame() }
        assertEquals(listOf(12), moves)
    }
}
