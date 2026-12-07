package li.songe.zadixsource.data


data class GlobalApp(
    val id: String,
    val enable: Boolean,
    val activityIds: List<String>,
    val excludeActivityIds: List<String>,
)

class GlobalRule(
    rule: RawSubscription.RawGlobalRule,
    g: ResolvedGlobalGroup,
    private val appInfo: AppInfo,
) : ResolvedRule(
    rule = rule,
    g = g,
) {
    val group = g.group
    private val matchAnyApp = rule.matchAnyApp ?: group.matchAnyApp ?: true
    private val matchLauncher = rule.matchLauncher ?: group.matchLauncher ?: false
    private val matchSystemApp = rule.matchSystemApp ?: group.matchSystemApp ?: false
    private val scopedApps = linkedMapOf<String, RawSubscription.RawGlobalApp>().apply {
        (group.apps ?: emptyList()).forEach { a -> this[a.id] = a }
        (rule.apps ?: emptyList()).forEach { child ->
            val parent = this[child.id]
            this[child.id] = if (parent == null) {
                child
            } else {
                child.copy(
                    enable = parent.enable,
                    activityIds = child.activityIds ?: parent.activityIds,
                    excludeActivityIds = child.excludeActivityIds ?: parent.excludeActivityIds,
                    versionCode = child.versionCode ?: parent.versionCode,
                    versionName = child.versionName ?: parent.versionName,
                )
            }
        }
    }
    val apps = mutableMapOf<String, GlobalApp>().apply {
        scopedApps.values.filter { it.id == appInfo.id }.forEach { a ->
            val enable = a.enable ?: (
                (a.versionCode?.match(appInfo.versionCode) ?: true) &&
                    (a.versionName?.match(appInfo.versionName) ?: true)
                )
            this[a.id] = GlobalApp(
                id = a.id,
                enable = enable,
                activityIds = getFixActivityIds(a.id, a.activityIds),
                excludeActivityIds = getFixActivityIds(a.id, a.excludeActivityIds),
            )
        }
    }

    override val type = "global"

    private val excludeAppIds = apps.filter { e -> !e.value.enable }.keys
    private val enableApps = apps.filter { e -> e.value.enable }

    /**
     * 内置禁用>用户配置>规则自带
     * 范围越精确优先级越高
     */
    override fun matchActivity(appId: String, activityId: String?): Boolean {
        // 规则自带禁用
        if (excludeAppIds.contains(appId)) {
            return false
        }

        // 用户自定义禁用
        if (excludeData.excludeAppIds.contains(appId)) {
            return false
        }
        if (activityId != null && excludeData.activityIds.contains(appId to activityId)) {
            return false
        }
        if (excludeData.includeAppIds.contains(appId)) {
            activityId ?: return true
            val app = enableApps[appId] ?: return true
            // 规则自带页面的禁用
            return !app.excludeActivityIds.any { e -> e.startsWith(activityId) }
        }

        // 范围比较
        val app = enableApps[appId]
        if (app != null) { // 规则自定义启用
            activityId ?: return true
            return app.activityIds.isEmpty() || app.activityIds.any { e -> e.startsWith(activityId) }
        } else {
            if (!matchLauncher && appInfo.launcher) {
                return false
            }
            if (!matchSystemApp && appInfo.system) {
                return false
            }
            return matchAnyApp
        }
    }

}
