package com.skiiwa.bugout

/*
 * 0.6.20 (tinkabot review HIGH): the ONE place notifications are posted. Every push goes AlertHub -> AlertNotifier -> PushGate,
 * with FeedMode.officialsDown() read at send time (Chris 7:33 CT: crowd-only never pushes while officials are up; grid-down it can).
 * 0.6.27 Perseus #1: grid-down = app-wide FeedMode OR (PER_AREA) the recipient's area flagged suspect (GridDownArea).
 * A grep test fails if `.notify(` / NotificationManagerCompat appear in any other file.
 */
class AlertHub(val feedMode: FeedMode = FeedMode(), sink: (AlertDecision) -> Unit) {
    /** 0.6.92: removes an official notification by tag (the event ended or no longer covers him). */
    @Volatile var canceler: (String) -> Unit = {}
    fun cancel(tag: String) = canceler(tag)
    val notifier = AlertNotifier({ feedMode.officialsDown() }, sink)
    private val sentKeys = mutableSetOf<String>()
    fun updateFeeds(feeds: List<FeedHealth>, nowMs: Long) = feedMode.update(feeds, nowMs)
    fun push(d: AlertDecision): Boolean = notifier.push(d)
    /** De-duplicated push (same text not re-sent). 0.6.92: official alerts dedupe by event tag + revision (OfficialAlertEngine owns
     *  the persisted event state); a post that failed (no permission, error) is not marked, so the next cycle retries it. */
    fun pushOnce(d: AlertDecision, down: Boolean = feedMode.officialsDown()): Boolean {
        val n = d.notif; val k = if (n != null) "n|${n.tag}|${n.rev}" else d.level.name + "|" + d.text; if (k in sentKeys) return false
        return notifier.push(d, down).also { if (it && n?.failed != true) sentKeys += k } }
    /** Per-area grid-down for a recipient at [at] (null = app-wide). */
    fun officialsDown(at: LatLon?) = GridDownArea.officialsDown(feedMode.officialsDown(), at)
    /** 0.6.26 Skippy #3/#10: one push per threat id; per-reporter / per-target budgets and 'this is false' taps for crowd only.
     *  Over budget = shown on the map, needs a second source (never dropped). */
    val budget = PushBudget()
    fun pushThreat(d: AlertDecision, threatId: String, reporter: String?, official: Boolean, nowMs: Long = System.currentTimeMillis(), at: LatLon? = null): Boolean {
        val down = officialsDown(at)
        if (!PushGate.mayPush(d, down)) return false
        if (budget.decide(threatId, reporter, official || PushGate.hasOfficial(d.sources), nowMs) != PushBudget.Verdict.PUSH) return false
        return pushOnce(d, down) }
}

object AppAlerts {
    /** Official feeds (tinkabot d967bac). Their FeedMode IS the app-wide grid-down signal for the hub. */
    @Volatile var officialFeeds: OfficialFeeds = OfficialFeeds.default()
    @Volatile var hub = AlertHub(officialFeeds.mode) {}   // no-op sink until init
    @Volatile private var inited = false
    @Volatile private var cyc: FeedCycle? = null
    @Synchronized fun init(c: android.content.Context) { if (inited) return; inited = true
        val app = c.applicationContext
        OfficialFeedParams.userAgent = "BugOutToolKit/${BuildConfig.VERSION_NAME} (Android; skiiwa bug-out-toolset)"
        officialFeeds = OfficialFeeds.default(cache = FileFeedCache(java.io.File(app.filesDir, "feeds")))
        val s = AndroidAlertSink(app); hub = AlertHub(officialFeeds.mode) { s.post(it); BugOut137.onPost(it) }.also { h -> h.canceler = { s.cancel(it); BugOut137.onCleared(it) } } }   // vc137: Bug Out tab reads posts/cancels (UI only)
    /** 0.6.92: event keys persist in filesDir/alerts/keys.json, so a restart or process death never re-alerts (FA-14). */
    @Synchronized fun cycle(c: android.content.Context): FeedCycle { init(c)
        return cyc ?: FeedCycle(officialFeeds, hub, store = AlertKeyStore(java.io.File(c.applicationContext.filesDir, "alerts/keys.json"))).also { cyc = it } }
}

class AndroidAlertSink(private val c: android.content.Context) {
    private val ch = "alerts"
    private fun nm() = androidx.core.app.NotificationManagerCompat.from(c)
    fun post(d: AlertDecision) {
        val spec = d.notif
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) { spec?.failed = true; return }
        if (android.os.Build.VERSION.SDK_INT >= 26) c.getSystemService(android.app.NotificationManager::class.java)
            .createNotificationChannel(android.app.NotificationChannel(ch, "Alerts", android.app.NotificationManager.IMPORTANCE_HIGH))
        if (spec == null) {   // crowd / quake / legacy items
            val n = androidx.core.app.NotificationCompat.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(if (d.level == AlertLevel.TOP) "Alert" else "Watch").setContentText(d.text)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH).build()
            runCatching { nm().notify(d.text.hashCode(), n) }; return }
        // 0.6.92 (Da Vinci §3): one notification per event, tag = event key, updated in place; sound only when new or risen.
        try {
            val n = androidx.core.app.NotificationCompat.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(spec.title).setContentText(spec.body)
                .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(spec.big))
                .setOnlyAlertOnce(spec.alertOnce).setSilent(spec.silent).setGroup(NotifSpec.GROUP)
                .setCategory(androidx.core.app.NotificationCompat.CATEGORY_ALARM)
                .setPriority(if (spec.lethal) androidx.core.app.NotificationCompat.PRIORITY_MAX else androidx.core.app.NotificationCompat.PRIORITY_HIGH).build()
            nm().notify(spec.tag, NotifSpec.ID, n)
            val sum = androidx.core.app.NotificationCompat.Builder(c, ch).setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Official alerts").setGroup(NotifSpec.GROUP).setGroupSummary(true).setOnlyAlertOnce(true).setSilent(true).build()
            runCatching { nm().notify(SUMMARY_TAG, NotifSpec.ID, sum) }
        } catch (e: Exception) { spec.failed = true } }
    fun cancel(tag: String) { runCatching { nm().cancel(tag, NotifSpec.ID) } }
    companion object { const val SUMMARY_TAG = "official:summary" }
}

/** 0.6.85 r3: low-importance, silent "Location" channel for the foreground location service (no alerts ride on it). */
object LocationChannel {
    fun ensure(c: android.content.Context, id: String) { if (android.os.Build.VERSION.SDK_INT < 26) return
        c.getSystemService(android.app.NotificationManager::class.java)?.createNotificationChannel(android.app.NotificationChannel(id, "Location", android.app.NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false); setShowBadge(false) }) }
}
