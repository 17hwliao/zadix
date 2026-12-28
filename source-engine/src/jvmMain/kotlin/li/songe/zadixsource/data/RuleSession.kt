package li.songe.zadixsource.data

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import li.songe.zadixsource.service.A11yContext

/** Owns the startup rule state for the current foreground app and submits through the host gate. */
class RuleSession(private val clock: java.util.function.LongSupplier) {
    private var app: AppInfo? = null
    private var activity: String? = null
    private var allRules: List<ResolvedRule> = emptyList()
    private var active: List<ResolvedRule> = emptyList()
    private var profile: StartupProfile? = null
    private var enabledCategories: Set<String> = emptySet()
    internal var lastTriggerAt = -1L
    internal var lastTriggerActivity: String? = null
    val currentActivity: String? get() = activity
    private var lastAcceptedAt: Long? = null
    internal var lastTriggerRule: ResolvedRule? = null

    fun now(): Long = clock.asLong

    val activeRules: List<ResolvedRule>
        get() = active

    @JvmOverloads
    fun foreground(
        profile: StartupProfile, app: AppInfo, activity: String, enteredAt: Long,
        enabledCategories: Set<String> = setOf(ResolvedRule.OPENING),
    ) {
        if (app != this.app || profile !== this.profile) {
            clear()
            this.app = app
            this.profile = profile
            allRules = profile.compile(app, this, enabledCategories)
            allRules.forEach { it.matchChangedTime = enteredAt }
        } else if (enabledCategories != this.enabledCategories) {
            val keepOpening = ResolvedRule.OPENING in this.enabledCategories &&
                ResolvedRule.OPENING in enabledCategories
            val retained = if (keepOpening) allRules.filter { it.isOpening } else emptyList()
            val added = profile.compile(app, this,
                if (keepOpening) enabledCategories - ResolvedRule.OPENING else enabledCategories)
            val time = now()
            added.forEach { it.matchChangedTime = if (it.isOpening) enteredAt else time }
            allRules = retained + added
            clearPreKeyChain()
        } else if (activity == this.activity) {
            return
        }
        this.enabledCategories = enabledCategories.toSet()
        val previous = active
        val next = allRules.filter { it.matchActivity(app.id, activity) }
        if (this.activity != null && activity != this.activity) {
            clearPreKeyChain()
            val transitionTime = now()
            for (rule in next) {
                val previouslyMatched = previous.contains(rule)
                when (rule.resetMatchType) {
                    ResetMatchType.Activity -> rule.resetState(transitionTime)
                    ResetMatchType.Match ->
                        if (!previouslyMatched) rule.resetState(transitionTime)

                    ResetMatchType.App -> Unit
                }
                if (!previouslyMatched) rule.matchChangedTime = transitionTime
            }
        }
        active = next
        this.activity = activity
    }

    fun clear() {
        app = null
        activity = null
        allRules = emptyList()
        active = emptyList()
        profile = null
        enabledCategories = emptySet()
        clearPreKeyChain()
        lastAcceptedAt = null
    }

    internal fun triggered(rule: ResolvedRule) {
        clearPreKeyChain()
        if (rule.isOpening) {
            lastTriggerRule = rule
            lastAcceptedAt = now()
        } else if (!rule.hasPreKeys && rule.hasNext) {
            lastTriggerRule = rule
            lastTriggerAt = now()
            lastTriggerActivity = activity
        }
    }

    internal fun isValidPreKeyChain(): Boolean =
        lastTriggerRule != null && lastTriggerAt >= 0 && lastTriggerActivity == activity &&
            now() - lastTriggerAt in 0..PRE_KEY_WINDOW_MS

    fun clearPreKeyChain() {
        lastTriggerRule = null
        lastTriggerAt = -1L
        lastTriggerActivity = null
    }

    fun hasActiveNonOpening(): Boolean = active.any { !it.isOpening }

    fun hasActivePreKeyChain(): Boolean = isValidPreKeyChain() && lastTriggerRule?.hasNext == true &&
        active.any { !it.isOpening && it.hasPreKeys && it.status.ok }

    fun opening(): Boolean =
        active.any { it.isOpening && inOpening(it) }

    private fun inOpening(rule: ResolvedRule): Boolean =
        now() - rule.matchChangedTime in 0..OPENING_LIMIT_MS

    fun nextOpeningWake(): Long {
        val rules = active.filter { it.isOpening && inOpening(it) }
        if (rules.isEmpty()) return -1
        val time = now()
        val deadlines = rules.mapNotNull { rule ->
            val deadline = when (rule.status) {
                RuleStatus.Status3 -> rule.matchChangedTime + rule.matchDelay
                RuleStatus.Status6 -> rule.actionDelayTriggerTime + rule.actionDelay
                RuleStatus.StatusOk, RuleStatus.Status5 ->
                    if (rule.checkForced() || time - rule.matchChangedTime < 5000) time + 200
                    else if (lastAcceptedAt?.let { time - it < 3000 } == true) time + 250
                    else null
                else -> null
            }
            deadline?.takeIf { it <= rule.matchChangedTime + OPENING_LIMIT_MS }
        }
        return deadlines.minOrNull()?.let { (it - time).coerceAtLeast(1L) } ?: -1
    }

    fun nextNonOpeningWake(): Long {
        val time = now()
        var earliest = Long.MAX_VALUE
        for (rule in active) {
            if (rule.isOpening) continue
            val chainEnd = if (rule.hasPreKeys && isValidPreKeyChain()) lastTriggerAt + PRE_KEY_WINDOW_MS
                else Long.MAX_VALUE
            val forcedEnd = rule.matchChangedTime + rule.matchDelayMs + rule.forcedLimitMs
            val deadline = when (rule.status) {
                RuleStatus.Status3 -> if (rule.matchDelayMs in 1..MAX_NON_OPENING_DELAY_MS)
                    rule.matchChangedTime + rule.matchDelayMs else continue
                RuleStatus.Status6 -> if (rule.actionDelayMs in 1..10_000L)
                    rule.actionDelayTriggerTime + rule.actionDelayMs else continue
                RuleStatus.StatusOk, RuleStatus.Status5 -> when {
                    time < forcedEnd && rule.checkForced() -> minOf(time + 300L, forcedEnd)
                    chainEnd != Long.MAX_VALUE && lastTriggerRule?.hasNext == true ->
                        minOf(time + 250L, chainEnd)
                    else -> continue
                }
                else -> continue
            }
            // Never spin on a forcedTime longer than the local cap, or beyond the chain.
            if (deadline > time && deadline <= chainEnd) earliest = minOf(earliest, deadline)
        }
        return if (earliest == Long.MAX_VALUE) -1L else earliest - time
    }

    fun nextWake(): Long {
        val opening = nextOpeningWake()
        val other = nextNonOpeningWake()
        return if (opening < 0 || other < 0) maxOf(opening, other) else minOf(opening, other)
    }

    class Match internal constructor(internal val rule: ResolvedRule, internal val node: AccessibilityNodeInfo) {
        fun isOpening(): Boolean = rule.isOpening
        fun id(): String = "source:${rule.subsItem.id}:${rule.type}:${rule.g.group.key}:${rule.index}"
    }

    fun query(root: AccessibilityNodeInfo): Match? = queryAll(root).firstOrNull()

    fun queryAll(root: AccessibilityNodeInfo): List<Match> = queryCategoryTracks(root, true, true)

    fun queryCategoryTracks(
        root: AccessibilityNodeInfo, includeOpening: Boolean, includeNonOpening: Boolean,
    ): List<Match> {
        val context = A11yContext(root)
        val result = mutableListOf<Match>()
        val candidates = active.filter {
            if (it.isOpening) includeOpening && inOpening(it)
            else includeNonOpening && it.isSafeNonOpeningAction
        }
        for (rule in candidates.sortedBy { (if (it.isOpening) 0 else 2) + (if (it.isPriority()) 0 else 1) }) {
            if (!rule.isOpening && !rule.hasPreKeys && hasActivePreKeyChain()) continue
            if (!rule.status.ok) continue
            val target = context.queryRule(rule, root)
            if (target == null || (!rule.isOpening && !target.isClickable)) {
                if (!rule.isOpening) rule.actionDelayTriggerTime = 0
                continue
            }
            if (!sameWindow(root, target)) continue
            if (rule.checkDelay()) continue
            if (rule.status.ok) result += Match(rule, target)
        }
        return result
    }

    fun submit(match: Match, service: AccessibilityService, root: AccessibilityNodeInfo): Boolean {
        val rule = match.rule
        if ((rule.isOpening && !inOpening(rule)) || rule !in active || !rule.status.ok) return false
        val target = A11yContext(root).queryRule(rule, root) ?: return false
        if (!sameWindow(root, target) || hasSensitivePrompt(root)) return false
        // Revalidate the node and its bounds immediately before executing an upstream action.
        val before = Rect().also { target.getBoundsInScreen(it) }
        if (!target.refresh() || !sameWindow(root, target)) return false
        if (target.text?.toString() in SENSITIVE_ACTIONS || target.contentDescription?.toString() in SENSITIVE_ACTIONS) {
            return false
        }
        val after = Rect().also { target.getBoundsInScreen(it) }
        val viewport = Rect().also { root.getBoundsInScreen(it) }
        if (before != after || !viewport.contains(after) || after.isEmpty) return false
        if (!rule.isOpening && (!rule.isSafeNonOpeningAction || !target.isClickable ||
                target != match.node || !rule.status.ok || (rule.hasPreKeys && !isValidPreKeyChain()))) return false
        val accepted = rule.performAction(service, target, viewport).result
        if (accepted) rule.trigger()
        return accepted
    }

    private fun sameWindow(root: AccessibilityNodeInfo, target: AccessibilityNodeInfo): Boolean =
        target.windowId == root.windowId && target.packageName?.toString() == root.packageName?.toString() &&
            target.isVisibleToUser && target.isEnabled

    private fun hasSensitivePrompt(root: AccessibilityNodeInfo): Boolean =
        SENSITIVE_PROMPTS.any { phrase ->
            root.findAccessibilityNodeInfosByText(phrase).any { node ->
                sameWindow(root, node) &&
                    (node.text?.toString() == phrase || node.contentDescription?.toString() == phrase)
            }
        }

    companion object {
        private const val PRE_KEY_WINDOW_MS = 3_000L
        private const val MAX_NON_OPENING_DELAY_MS = 15_000L
        private const val OPENING_LIMIT_MS = 15_000L
        private val SENSITIVE_PROMPTS = listOf("用户协议与隐私政策", "请输入密码", "请输入验证码", "确认支付")
        private val SENSITIVE_ACTIONS = setOf("同意", "同意并继续", "允许", "授权", "确认支付")
    }
}
