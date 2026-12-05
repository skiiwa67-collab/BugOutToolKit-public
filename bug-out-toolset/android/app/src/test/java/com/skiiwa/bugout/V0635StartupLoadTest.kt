package com.skiiwa.bugout

import android.content.SharedPreferences
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** In-memory SharedPreferences for JVM tests (apply() is synchronous). */
class MemPrefs : SharedPreferences {
    val m = HashMap<String, Any?>()
    override fun getAll(): MutableMap<String, *> = m
    override fun getString(k: String, d: String?) = m[k] as String? ?: d
    @Suppress("UNCHECKED_CAST") override fun getStringSet(k: String, d: MutableSet<String>?) = m[k] as MutableSet<String>? ?: d
    override fun getInt(k: String, d: Int) = m[k] as Int? ?: d
    override fun getLong(k: String, d: Long) = m[k] as Long? ?: d
    override fun getFloat(k: String, d: Float) = m[k] as Float? ?: d
    override fun getBoolean(k: String, d: Boolean) = m[k] as Boolean? ?: d
    override fun contains(k: String) = k in m
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val p = HashMap<String, Any?>(); var clr = false
        override fun putString(k: String, v: String?) = apply { p[k] = v }
        override fun putStringSet(k: String, v: MutableSet<String>?) = apply { p[k] = v }
        override fun putInt(k: String, v: Int) = apply { p[k] = v }
        override fun putLong(k: String, v: Long) = apply { p[k] = v }
        override fun putFloat(k: String, v: Float) = apply { p[k] = v }
        override fun putBoolean(k: String, v: Boolean) = apply { p[k] = v }
        override fun remove(k: String) = apply { p[k] = null }
        override fun clear() = apply { clr = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() { if (clr) m.clear(); p.forEach { (k, v) -> if (v == null) m.remove(k) else m[k] = v } }
    }
}

/** 0.6.35 bug fix: every saved cyber choice applies at app startup, before Settings is ever opened. */
class V0635StartupLoadTest {
    @After fun tearDown() = CyberStore.resetAll()

    @Test fun startupUsesTheOneLoadPath() {
        val main = java.io.File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(main.contains("CyberStore.load(ctx.getSharedPreferences(\"cyber\", 0))"))
        assertFalse("startup must not load only the 0.6.31 subset", main.contains("Cyber031Prefs.load("))
    }

    @Test fun savedChoicesApplyWithoutOpeningSettings() {
        CyberStore.resetAll()
        CyberParams.smsFallback = true; CyberParams.gpsSuspectFixDetection = false; CyberParams.requirePhoneSelfTest = true
        CyberSettings.shareReportsToOfficialFeed = false; CyberSettings.shareRansomScreenPhotos = true
        CyberSettings.criticalGroupsBarMode = CriticalBarMode.BOTH_MODES
        CyberConfidence.allClearRequires = AllClearRule.ANY_REPORT
        val p = MemPrefs(); CyberStore.save(p)
        CyberStore.resetAll()                                  // "app restart": in-memory defaults again
        assertFalse(CyberParams.smsFallback)
        CyberStore.load(p)                                     // what MainActivity now runs at startup
        assertTrue(CyberParams.smsFallback); assertFalse(CyberParams.gpsSuspectFixDetection); assertTrue(CyberParams.requirePhoneSelfTest)
        assertFalse(CyberSettings.shareReportsToOfficialFeed); assertTrue(CyberSettings.shareRansomScreenPhotos)
        assertEquals(CriticalBarMode.BOTH_MODES, CyberSettings.criticalGroupsBarMode)
        assertEquals(AllClearRule.ANY_REPORT, CyberConfidence.allClearRequires)
    }

    @Test fun emptyPrefsGiveDefaults() {
        CyberStore.resetAll(); CyberStore.load(MemPrefs())
        assertFalse(CyberParams.smsFallback); assertEquals(CriticalBarMode.OFFICIALS_UP_ONLY, CyberSettings.criticalGroupsBarMode)
        assertEquals(AllClearRule.SAME_AS_DOWN, CyberConfidence.allClearRequires)
    }
}
