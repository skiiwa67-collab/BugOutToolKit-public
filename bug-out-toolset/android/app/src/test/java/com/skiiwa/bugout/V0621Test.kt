package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0621Test {
    private val H = 3_600_000L

    @Test fun d68_hospitalStatusNeverPushes() {
        for (down in listOf(false, true)) for (src in listOf(SourceKind.OFFICIAL, SourceKind.CROWD)) {
            val d = AlertDecision(AlertLevel.TOP, "Baylor: diverting", setOf(src), hospitalStatus = true)
            assertFalse("hospital $src down=$down", PushGate.mayPush(d, down))
        }
        assertTrue(PushGate.mayPush(AlertDecision(AlertLevel.TOP, "Tornado warning", setOf(SourceKind.OFFICIAL)), false))
    }

    @Test fun d60_unansweredPromptRepeatsEvery6h() {
        var a = AttackAlerts.start(0, AlertMode.NORMAL)
        for (h in listOf(6L, 9L, 12L, 18L, 24L)) a = AttackAlerts.step(a, AttackEvent.Tick, AlertMode.NORMAL, h * H)
        assertEquals(AttackState.PROMPTING, a.state)
        assertEquals(4, a.history.count { it == "prompt" })   // 6, 12, 18, 24 (not 9)
        assertTrue(AttackAlerts.visible(a))
    }

    @Test fun d60_repromptIsSettingThatWarnsNotClamps() {
        val old = AlertParams.stillActiveRepromptH
        try {
            AlertParams.stillActiveRepromptH = 48.0; AlertParams.check()
            assertEquals(48.0, AlertParams.stillActiveRepromptH, 0.0)
            assertNotNull(Tunables.warnings["stillActiveRepromptH"])
        } finally { AlertParams.stillActiveRepromptH = old; AlertParams.check() }
    }
}
