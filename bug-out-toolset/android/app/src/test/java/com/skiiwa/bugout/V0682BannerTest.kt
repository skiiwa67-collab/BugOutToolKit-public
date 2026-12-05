
class V0682BannerReplacesChipTest {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    @org.junit.Test fun bannerReplacesKeptChipDuringNav() {
        val m = src("MainActivity.kt")
        org.junit.Assert.assertFalse(m.contains("bannerAhead"))   // vc126: banner replaced by Clear126 popup
        org.junit.Assert.assertTrue(m.contains("TruckModeChips(truck, if (CaveatOnce.inChips(navActive)) navCaveat()?.takeIf { Toast124.conflict(it) } else null,"))
        org.junit.Assert.assertTrue(m.contains("truckWarn = null, truckWarnTiny = null, postedCar = false /* vc124"))
    }
}
