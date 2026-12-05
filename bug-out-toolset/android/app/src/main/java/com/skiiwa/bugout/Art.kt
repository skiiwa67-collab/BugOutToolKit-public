package com.skiiwa.bugout

/** 0.6.25: Da Vinci's approved art (bug-out-toolset-20261013). md5-checked against the source folders at wire time.
 *  Words are never baked into art; labels come from the JSON (a11y + app copy). The icons' placeholder line
 *  ("... take shelter now") from the crowd-state mockups is NOT shipped. Old drawables are left in place. */
object DisasterIcons {
    /** disaster-icons-v5 (ic_badge_hp_vehicle_v2, not the v4 badge). Cyber is parked: its icon is not wired. */
    val ALL: List<Pair<String, Int>> = listOf(
        "Active threat" to R.drawable.ic_disaster_active_threat, "Aircraft crash" to R.drawable.ic_disaster_aircraft_crash,
        "Avalanche" to R.drawable.ic_disaster_avalanche, "Boil-water notice" to R.drawable.ic_disaster_boil_water,
        "Drought" to R.drawable.ic_disaster_drought, "Dust storm" to R.drawable.ic_disaster_dust_storm,
        "EMP" to R.drawable.ic_disaster_emp, "EMP (alt)" to R.drawable.ic_disaster_emp_alt, "Explosion" to R.drawable.ic_disaster_explosion,
        "Extreme heat" to R.drawable.ic_disaster_extreme_heat, "Hazmat transport" to R.drawable.ic_disaster_hazmat_transport,
        "High wind" to R.drawable.ic_disaster_high_wind, "Hospital diversion" to R.drawable.ic_disaster_hospital_diversion,
        "Ice storm" to R.drawable.ic_disaster_ice_storm, "Landslide" to R.drawable.ic_disaster_landslide,
        "Meteorite" to R.drawable.ic_disaster_meteorite, "Mine collapse" to R.drawable.ic_disaster_mine_collapse,
        "Nuclear detonation" to R.drawable.ic_disaster_nuclear_detonation, "Power outage" to R.drawable.ic_disaster_outage,
        "Pandemic" to R.drawable.ic_disaster_pandemic, "Sinkhole" to R.drawable.ic_disaster_sinkhole,
        "Smoke / air quality" to R.drawable.ic_disaster_smoke_aq, "Space weather" to R.drawable.ic_disaster_space_weather,
        "Straight-line winds" to R.drawable.ic_disaster_straight_line_winds, "Straight-line winds + hail" to R.drawable.ic_disaster_straight_line_winds_hail,
        "Structural collapse" to R.drawable.ic_disaster_structural_collapse, "Thunderstorm" to R.drawable.ic_disaster_thunderstorm,
        "Tsunami" to R.drawable.ic_disaster_tsunami, "Volcano" to R.drawable.ic_disaster_volcano, "Winter storm" to R.drawable.ic_disaster_winter_storm)
    val BADGES: List<Pair<String, Int>> = listOf("Attack" to R.drawable.ic_badge_attack, "Hospital diversion" to R.drawable.ic_badge_hospital_diversion,
        "High-priority vehicle" to R.drawable.ic_badge_hp_vehicle_v2, "Officials offline" to R.drawable.ic_officials_offline)
    const val OFFICIALS_OFFLINE = "Officials offline"
}

/** tornado-strength-v3: 7 buttons. Your estimate, not official. Labels from assets/tornado_strength_labels.json. */
object TornadoStrength {
    data class Pick(val key: String, val icon: Int, val a11y: String, val shows: String)
    const val ASSET = "tornado_strength_labels.json"
    private val ICONS = mapOf("1_branches" to R.drawable.ic_tstr_1_branches, "2_shingles" to R.drawable.ic_tstr_2_shingles,
        "3_roof_off" to R.drawable.ic_tstr_3_roof_off, "4_walls_down" to R.drawable.ic_tstr_4_walls_down, "5_flattened" to R.drawable.ic_tstr_5_flattened,
        "6_cars_cows" to R.drawable.ic_tstr_6_cars_cows, "7_cant_tell" to R.drawable.ic_tstr_7_cant_tell)
    fun parse(json: String): List<Pick> { val o = org.json.JSONObject(json).getJSONObject("picks")
        return ICONS.keys.filter { o.has(it) }.map { k -> val p = o.getJSONObject(k); Pick(k, ICONS.getValue(k), p.optString("a11y"), p.optString("app_shows")) } }
    fun load(c: android.content.Context) = runCatching { parse(c.assets.open(ASSET).bufferedReader().readText()) }.getOrDefault(emptyList())
    const val NOTE = "Your estimate, not official"
}

/** encyclopedia-v8 entry #10 (airborne hazard): diagrams + labels from assets/encyclopedia/enc_10_labels.json. Shown on
 *  the chemical-leak and radiation entries. Never rotated. Sourced step text stays as is; these are diagrams + captions only. */
object Enc10Art {
    const val ASSET = "encyclopedia/enc_10_labels.json"
    val DRAWABLES = linkedMapOf("escape" to R.drawable.enc_10_escape, "shelter" to R.drawable.enc_10_shelter, "shelter_wind" to R.drawable.enc_10_shelter_wind,
        "calm" to R.drawable.enc_10_calm, "branch_radiation" to R.drawable.enc_10_branch_radiation, "branch_radiation_blast" to R.drawable.enc_10_branch_radiation_blast,
        "branch_smoke_building" to R.drawable.enc_10_branch_smoke_building, "branch_smoke_wildfire" to R.drawable.enc_10_branch_smoke_wildfire,
        "branch_heavy_gas" to R.drawable.enc_10_branch_heavy_gas, "branch_heavy_gas_outdoor" to R.drawable.enc_10_branch_heavy_gas_outdoor,
        "branch_unknown_chemical" to R.drawable.enc_10_branch_unknown_chemical, "branch_propane_addon" to R.drawable.enc_10_branch_propane_addon)
    val CALM_ICON = R.drawable.ic_wind_calm
    val FOR_ENTRY = mapOf("chemical_leak" to listOf("escape", "shelter", "shelter_wind", "calm", "branch_heavy_gas", "branch_heavy_gas_outdoor", "branch_unknown_chemical", "branch_propane_addon"),
        "radiation" to listOf("branch_radiation", "branch_radiation_blast"), "wildfire" to listOf("branch_smoke_wildfire"))
    data class Labels(val title: String, val subtitles: Map<String, String>, val strings: Map<String, String>, val keys: Map<String, List<String>>)
    fun parse(json: String): Labels { val o = org.json.JSONObject(json); val h = o.getJSONObject("header")
        val sub = h.getJSONObject("subtitles").let { s -> s.keys().asSequence().associateWith { s.getString(it) } }
        val str = o.getJSONObject("strings_en").let { s -> s.keys().asSequence().associateWith { s.getString(it) } }
        val v = o.getJSONObject("variants"); val keys = v.keys().asSequence().associateWith { k -> val a = v.getJSONArray(k); (0 until a.length()).map { a.getJSONObject(it).getString("key") } }
        return Labels(h.getString("title"), sub, str, keys) }
    fun load(c: android.content.Context) = runCatching { parse(c.assets.open(ASSET).bufferedReader().readText()) }.getOrNull()
    /** Caption for a variant: subtitle, then its label strings in anchor order. Placeholder alarm lines are never added. */
    fun caption(l: Labels, variant: String) = CaptionDedup.join(listOfNotNull(l.subtitles[variant]) + l.keys[variant].orEmpty().mapNotNull { l.strings[it] })   // 0.6.28 Da Vinci #5
}

/** 0.6.25 Saxon #3 + Da Vinci review: pin label is readable; coordinates are small secondary text. No network geocoding. */
object PinLabel {
    fun name(pin: LatLon, saved: List<Pair<String, LatLon>>): String =
        saved.firstOrNull { haversineKm(it.second, pin) * 1000 <= 30 }?.first ?: "Dropped pin"
    fun coords(pin: LatLon) = "%.5f, %.5f".format(java.util.Locale.US, pin.lat, pin.lng)
    /** Da Vinci: "MY PIN · <distance> · ~<time>" (+ a by-road chip drawn by the screen when byRoad). */
    fun row(d: MyPlans.Dest?): String = "MY PIN" + (d?.distMi?.let { " · ${Us.approxMi(it)}" } ?: "") + (d?.etaMin?.let { " · ~${TripEta.dur(it)}" } ?: "")
    fun byRoad(d: MyPlans.Dest?) = d != null && !d.estimated && d.source.contains("route to pin")
}
