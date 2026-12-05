package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc113 items 1-4 (Da Vinci v1-d; Saxon gate vc112-v1 MF1.1-MF4.2, Q3). Synthetic points only (0,0 origin). */
class V0697Vc113Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val main get() = src("MainActivity.kt")
    private val km = 1.0 / 111.32                          // ~1 km of latitude in degrees
    private fun n(k: Double) = LatLon(k * km, 0.0)
    private fun road(end: LatLon) = RoadRoute(listOf(LatLon(0.0, 0.0), end), 1.0, 2.0, emptyList(), "Valhalla", emptyList())

    // ---- item 1: Routes legend -> Layers › Routes ----
    @Test fun i1RowsAreTheOldLegendRows() {
        val fam = listOf(Ov(listOf(n(0.0), n(1.0)), "#CC79A7", label = "Ann"), Ov(listOf(n(0.0)), "#000000"), Ov(listOf(n(0.0), n(2.0)), "#56B4E9", member = "Bo"))
        val rows = RouteKey.rows(fam, emptyList())
        assertEquals(2, rows.size); assertEquals("Ann", rows[0].third); assertEquals("Bo", rows[1].third)
        assertEquals(RouteLayers.rid(fam[0].style(), "0"), rows[0].first); assertEquals(RouteLayers.rid(fam[2].style(), "2"), rows[1].first)
        assertTrue(src("RouteKey.kt").contains("+ CtxPick.rows(ctxLines)"))
    }
    @Test fun i1ToggleAndRotation() {
        assertEquals("a", RouteKey.toggle(null, "a")); assertNull(RouteKey.toggle("a", "a")); assertEquals("b", RouteKey.toggle("a", "b"))
        // MF1.1: the pick survives rotation (rememberSaveable String?, Bundle-safe) and the map reads/writes it, not its own remember
        assertTrue(main.contains("val pinKeys = rememberPinKeys(ctx)")); assertTrue(src("LongPressMenu.kt").contains("rememberSaveable(saver = PinKeys.SAVER) { PinKeys()"))   // vc114 H6: moved to a helper
        assertTrue(main.contains("var routeSel by pinKeys.routeSel"))
        // rotation = save -> Bundle-safe list -> restore: every field comes back (synthetic 0,0 points)
        val k = PinKeys(); k.held.value = "h"; k.nav.value = "n"; k.routeSel.value = "fam:1"; k.via.value = Place("n", LatLon(0.001, 0.0)); k.menu.value = null
        val l = PinKeys.save(k); assertTrue(l.all { it is String || it is Double || it is Int })
        val r = PinKeys.restore(l)!!; assertEquals("h", r.held.value); assertEquals("n", r.nav.value); assertEquals("fam:1", r.routeSel.value)
        assertEquals(Place("n", LatLon(0.001, 0.0)), r.via.value); assertNull(r.menu.value)
        assertNull(PinKeys.restore(PinKeys.save(PinKeys()))!!.routeSel.value)
        assertTrue(main.contains("routeSel = routeSel, onRouteSel = { routeSel = it }"))
        assertTrue(main.contains("RoutesLayersSection(RouteKey.rows(familyPaths, ctxLines), navActive, routeSel) { routeSel = it }"))
        assertTrue(src("MapView.kt").contains("var selRid by remember { RouteKey.Sel(selIn, selCb) }"))
    }
    @Test fun i1MapLegendGone() {
        val ma = src("MapView.kt"); assertFalse(ma.contains("Routes ▸")); assertFalse(ma.contains("legOpen"))
        assertTrue(src("RouteKey.kt").contains("testTag(\"layers:routes\")"))
    }

    // ---- item 2: theme picker always shown ----
    @Test fun i2ThemePickerAlwaysShown() {
        val l = src("LayersSheet.kt"); assertFalse(l.contains("themesOpen")); assertTrue(l.contains("testTag(\"layers:themeRow\")"))
    }

    // ---- item 3: long-press menu, held pin, tail ----
    @Test fun i3TailRules() { Us.metric = false
        val pin = n(1.0)
        val near = road(n(1.0 - 0.48)); assertEquals("Road ends 0.3 mi from pin", PinReach.tailText(near, pin)); assertEquals(2, PinReach.tail(near, pin)!!.size)
        val touching = road(n(1.0 - 0.01)); assertNull(PinReach.tail(touching, pin)); assertFalse(PinReach.far(touching, pin))     // < 20 m: no tail
        val off = road(n(1.0 - 8.05)); assertTrue(PinReach.far(off, pin)); assertNull(PinReach.tail(off, pin))                       // MF3.2 AT: 5 mi off-road -> NoRoute, no tail
        assertNull(PinReach.tail(null, pin)); assertNull(PinReach.tail(road(n(0.0)).copy(estimate = true), pin))                  // never without a real road route
        assertTrue(main.contains("|| (pinNav && !navBusy && PinReach.far(navRoute, pinD))"))
        assertTrue(src("RouteKit.kt").contains("end of the costing-snapped road route") || src("RouteKit.kt").contains("costing-snapped"))
    }
    @Test fun i3MenuRowsAndLabels() {
        assertEquals(listOf(LongPressMenu.DROP, LongPressMenu.NAV, HomeWork.SET_HOME, HomeWork.SET_WORK, LongPressMenu.CANCEL), LongPressMenu.rows(false, false))
        assertEquals(listOf(LongPressMenu.DROP, LongPressMenu.NAV, HomeWork.MOVE_HOME, HomeWork.MOVE_WORK, LongPressMenu.CANCEL), LongPressMenu.rows(true, true))
        assertEquals(HomeWork.needsConfirm(true), HomeWork.homeLabel(true) == HomeWork.MOVE_HOME)
    }
    @Test fun i3YourLocation() {   // MF3.4: within YOU_KEEPOUT_DP (22) of the me-dot
        assertTrue(LongPressMenu.isYou(0f, 22f * 2.625f, 2.625f)); assertFalse(LongPressMenu.isYou(0f, 23f * 2.625f, 2.625f))
        assertEquals(LongPressMenu.YOU, LongPressMenu.title(n(0.0), true))
        assertTrue(src("MapView.kt").contains("LongPressMenu.isYou(a.x - b.x, a.y - b.y, ctx.resources.displayMetrics.density)"))
    }
    @Test fun i3HomeStoreSingleWriter() {   // MF3.1
        val all = File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name.endsWith(".kt") }
        assertEquals(1, all.sumOf { Regex("""HomeStore\.set\(""").findAll(it.readText()).count() })
        val lp = src("LongPressMenu.kt"); assertFalse(lp.contains("HomeStore")); assertFalse(lp.contains("confirmSet"))
        assertTrue(main.contains("onHome = { lpMenu = null; setHome(p.at) }, onWork = { lpMenu = null; setWork(p.at) }"))
    }
    @Test fun i3HoldAndNavigate() {   // Q3 AT3.11-3.13
        assertTrue(main.contains("&& !navPreview && !pinHold"))                                   // held = not guidance; Navigate here un-holds (navActive true)
        assertTrue(main.contains("val b = if (pinHold) null else pinViaAt ?: pinD"))               // AT3.11: no route request while held
        assertTrue(Regex("""produceState<RoadRoute\?>\(null, pinD, alertFrom, engine, plans\.travel, pinHold\)""").containsMatchIn(main))
        assertTrue(main.contains("pinHeldKey = PinReach.key(kept); pinNavKey = \"\"; pinVia = null; BLog.i(\"BugOutNav\")") && main.contains("\"pin kept (held)\" else \"cleared\""))   // AT3.13, vc114: a kept pin stays held
        assertTrue(main.contains("onDrop = { lpMenu = null; dropHeld(p.at) }, onNavigate = { lpMenu = null; PinMenu.navigate(ctx, p) { navigateHere(it) } }"))   // vc114 E5
        val nh = main.substringAfter("fun navigateHere(").substringBefore("\n"); assertTrue(nh.contains("pinNavKey = k; pinHeldKey = \"\""))
        val dh = main.substringAfter("fun dropHeld(").substringBefore("\n"); assertTrue(dh.contains("pinHeldKey = PinReach.key(ll)"))
        // AT3.5 / 3.5-c: pinMode still sets the pin and navigates exactly as vc111 (never held)
        assertTrue(main.contains("if (pinMode) { freshPin(); setPlans(plans.copy(pin = ll)); pinMode = false; pinHeldKey = \"\"; pinNavKey = \"\"; navLabel = \"MY PIN\""))
        assertEquals(PinReach.key(n(1.0)), PinReach.key(n(1.0))); assertNotEquals(PinReach.key(n(1.0)), PinReach.key(n(1.1))); assertEquals("", PinReach.key(null))
    }
    @Test fun i3CardNavigateOnlyOnMyPin() {
        val f = {}
        assertSame(f, PinNav.of(PinTap.Rec(PinNotes.Target.Mine(n(0.0)), "MY PIN", "", false, null), f))
        assertTrue(src("MapView.kt").contains("customActions = listOf(CustomAccessibilityAction(LongPressMenu.A11Y_ACTION)"))   // MF3.5
    }
    @Test fun i3RoseLongPressStillPassesAndTapsWork() {   // MF3.6: long-press on the rose / pin goes to the map (menu); tap + double still the rose's
        val g = RoseTap.Gesture(slopPx = 24f, doubleMs = 300L, longMs = 400L, doubleSlopPx = 300f)
        g.down(0, 10f, 10f); assertEquals(RoseTap.Out.PASS, g.longTimeout())
        val t = RoseTap.Gesture(24f, 300L, 400L, 300f); t.down(1000, 10f, 10f); assertEquals(RoseTap.Out.TAP, t.up(1050, 10f, 10f))
        t.down(1200, 10f, 10f); assertEquals(RoseTap.Out.DOUBLE, t.up(1250, 10f, 10f))
        assertTrue(src("MapView.kt").contains("m.addOnMapLongClickListener { ll -> LongPressMenu.lastYou ="))
    }

    // ---- item 4: scale bar + attribution keep-outs ----
    @Test fun i4KeepOutsAndLabels() {
        val ma = src("MapView.kt")
        assertTrue(ma.contains(".keepOut(MapAttr.KO_SCALE)")); assertFalse(ma.contains("keepOutWin")); assertTrue(ma.contains("if (mpp > 0) ScaleBar(mpp"))   // dropped (and cleared) when mpp <= 0
        assertTrue(ma.contains("KeepOut.set(KO_ATTRIB, union(badges.map"))
        assertNull(MapAttr.union(emptyList()))
        // MF4.1: labels are blocked by every KeepOut.all rect ("ko-\$k"), so the new keys suppress labels only inside their rects
        assertTrue(ma.contains("st.addImage(\"ko-\$k\", MapLabelKit.block(w, h))"))
        // MF4.2 + A2-MF4b: the new keep-outs are ROOT px like every KeepOut rect (keepOut = boundsInRoot; attrib = window px minus the compose root's window offset)
        assertTrue(src("MapLabelKit.kt").contains("KeepOut.set(key, it.boundsInRoot(), d)")); assertFalse(src("MapLabelKit.kt").contains("keepOutWin"))
        assertTrue(ma.contains("val r0 = rootInWindow(v)")); assertTrue(ma.contains("(p[0] - r0[0]).toFloat(), (p[1] - r0[1]).toFloat()"))
    }
}
