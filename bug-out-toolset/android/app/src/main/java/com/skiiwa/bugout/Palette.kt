package com.skiiwa.bugout

/** Da Vinci v3 palette (Okabe-Ito/Tol based). Color is never the only key: each category also has a unique icon. */
data class Pal(val label: String, val base: String, val dark: String, val sun: String, val icon: Int, val ink: String)

object Palette {
    const val CANT_MAKE_IT = "#C00000"
    val P = mapOf(
        "family" to Pal("Family", "#CC79A7", "#E39BC4", "#A4417F", R.drawable.ic_person, "#000000"),
        "fire" to Pal("Fire", "#D55E00", "#F07A2A", "#B04A00", R.drawable.ic_fire_truck, "#FFFFFF"),
        "police" to Pal("Police", "#0072B2", "#3D9BE0", "#005A8C", R.drawable.ic_police_cruiser, "#FFFFFF"),
        "hospital" to Pal("Hospital", "#F2F2F2", "#F2F2F2", "#FFFFFF", R.drawable.ic_hospital, "#000000"),
        "shelter" to Pal("Shelter", "#009E73", "#2BC496", "#007A59", R.drawable.ic_shelter, "#000000"),
        "power" to Pal("Power plant", "#E69F00", "#F2B533", "#B87F00", R.drawable.ic_power_plant, "#000000"),
        "substation" to Pal("Substation", "#472300", "#B89400", "#6B5300", R.drawable.ic_substation, "#FFFFFF"),
        "water" to Pal("Water", "#56B4E9", "#7CC8F2", "#1F78B4", R.drawable.ic_water_tower, "#000000"),
        "school" to Pal("School", "#882255", "#C04A86", "#882255", R.drawable.ic_school, "#FFFFFF"),
        "worship" to Pal("Worship", "#AA4499", "#C96BB9", "#88337A", R.drawable.ic_worship, "#FFFFFF"),
        "bigbox" to Pal("Big-box", "#44AA99", "#5FC7B5", "#2E7D70", R.drawable.ic_big_box, "#000000"),
        "rec" to Pal("Rec center", "#117733", "#2EA556", "#0B5A26", R.drawable.ic_rec_center, "#FFFFFF"),
        "lake" to Pal("Lake", "#332288", "#6677DD", "#332288", R.drawable.ic_lake, "#FFFFFF"),
        "stadium" to Pal("Stadium", "#888888", "#AAAAAA", "#555555", R.drawable.ic_stadium, "#000000"),
        "hazard" to Pal("Hazard", "#F0E442", "#F0E442", "#F0E442", R.drawable.ic_hazard, "#000000"),
    )
    /** Our hotspot categories -> v3 palette keys (some merge: social facility->shelter, community->rec, fairground->stadium). */
    val CAT = mapOf("fire" to "fire", "police" to "police", "hospital" to "hospital", "nss_shelter" to "shelter", "shelter" to "shelter",
        "power" to "power", "substation" to "substation", "water" to "water", "school" to "school", "church" to "worship",
        "bigbox" to "bigbox", "rec" to "rec", "community" to "rec", "lake" to "lake", "stadium" to "stadium", "fairground" to "stadium")
    fun of(cat: String): Pal = P.getValue(CAT[cat] ?: "stadium")
}
