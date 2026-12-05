package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class ContactsCard126Test {
    @Test fun cardRenamedKeepsLook() { assertEquals("Contacts", Area.Family.title); assertEquals("♥", Area.Family.glyph); assertEquals("settings/family", Area.Family.route); assertEquals("Contacts", SettingsGroups.FAMILY) }
    @Test fun subtitle() { assertEquals("3 contacts · Family routing off", ContactsCard126.sub(3, false)); assertEquals("1 contact · Family routing on", ContactsCard126.sub(1, true)) }
    @Test fun searchFindsBoth() { assertTrue(SettingsGroups.matches("Contacts", "family")); assertTrue(SettingsGroups.matches("Contacts", "contacts")) }
}
