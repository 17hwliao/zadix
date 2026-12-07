package li.songe.zadixsource.data

import android.graphics.Rect
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import li.songe.zadixsource.service.checkSelector
import kotlinx.serialization.json.Json
import li.songe.json5.Json5
import li.songe.selector.Selector
import net.objecthunter.exp4j.Expression
import net.objecthunter.exp4j.ExpressionBuilder


data class RawSubscription(
    val id: Long,
    val name: String,
    val version: Int,
    val author: String? = null,
    val updateUrl: String? = null,
    val supportUri: String? = null,
    val checkUpdateUrl: String? = null,
    val globalGroups: List<RawGlobalGroup> = emptyList(),
    val categories: List<RawCategory> = emptyList(),
    val apps: List<RawApp> = emptyList(),
) {
    // 重写 equals 和 hashCode 便于 compose 重组比较
    override fun equals(other: Any?): Boolean {
        return other === this
    }

    override fun hashCode(): Int {
        var result = super.hashCode()
        result = 31 * result + id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + version
        return result
    }

    val categoryToGroupsMap by lazy {
        val allAppGroups = apps.flatMap { a -> a.groups.map { g -> g to a } }
        allAppGroups.groupBy { g ->
            categories.find { c -> g.first.name.startsWith(c.name) }
        }
    }

    val categoryToAppMap by lazy {
        val map = mutableMapOf<RawCategory, MutableList<RawApp>>()
        categories.forEach { c ->
            apps.forEach { a ->
                if (a.groups.any { g -> g.name.startsWith(c.name) }) {
                    val list = map[c]
                    if (list == null) {
                        map[c] = mutableListOf(a)
                    } else {
                        list.add(a)
                    }
                }
            }
        }
        map
    }

    val groupToCategoryMap by lazy {
        val map = mutableMapOf<RawAppGroup, RawCategory>()
        categoryToGroupsMap.forEach { (key, value) ->
            value.forEach { (g) ->
                if (key != null) {
                    map[g] = key
                }
            }
        }
        map
    }

    private val appGroups by lazy {
        apps.flatMap { a -> a.groups }
    }

    val groupsSize by lazy {
        appGroups.size + globalGroups.size
    }

    val numText by lazy {
        val appsSize = apps.size
        val appGroupsSize = appGroups.size
        val globalGroupSize = globalGroups.size
        if (appGroupsSize + globalGroupSize > 0) {
            if (globalGroupSize > 0) {
                "${globalGroupSize}全局" + if (appGroupsSize > 0) {
                    "/"
                } else {
                    ""
                }
            } else {
                ""
            } + if (appGroupsSize > 0) {
                "${appsSize}应用/${appGroupsSize}规则组"
            } else {
                ""
            }
        } else {
            "暂无规则"
        }
    }


    data class RawApp(
        val id: String,
        val name: String?,
        val groups: List<RawAppGroup> = emptyList(),
    )


    data class RawCategory(val key: Int, val name: String, val enable: Boolean?)


    data class Position(
        val left: String?, val top: String?, val right: String?, val bottom: String?,
        val x: String? = null, val y: String? = null,
    ) {
        private val leftExp by lazy { getExpression(left) }
        private val topExp by lazy { getExpression(top) }
        private val rightExp by lazy { getExpression(right) }
        private val bottomExp by lazy { getExpression(bottom) }
        private val xExp by lazy { getExpression(x) }
        private val yExp by lazy { getExpression(y) }

        private val horizontal by lazy {
            when {
                leftExp != null -> "left"
                rightExp != null -> "right"
                xExp != null -> "x"
                else -> null
            }
        }
        private val vertical by lazy {
            when {
                topExp != null -> "top"
                bottomExp != null -> "bottom"
                yExp != null -> "y"
                else -> null
            }
        }

        val isValid by lazy { horizontal != null && vertical != null }

        /**
         * return (x, y)
         */
        fun calc(rect: Rect): Pair<Float, Float>? {
            if (!isValid) return null
            arrayOf(
                leftExp, topExp, rightExp, bottomExp, xExp, yExp
            ).forEach { exp ->
                if (exp != null) {
                    setVariables(exp, rect)
                }
            }
            try {
                val xValue = when (horizontal) {
                    "left" -> rect.left + leftExp!!.evaluate().toFloat()
                    "right" -> rect.right - rightExp!!.evaluate().toFloat()
                    "x" -> xExp!!.evaluate().toFloat()
                    else -> return null
                }
                val yValue = when (vertical) {
                    "top" -> rect.top + topExp!!.evaluate().toFloat()
                    "bottom" -> rect.bottom - bottomExp!!.evaluate().toFloat()
                    "y" -> yExp!!.evaluate().toFloat()
                    else -> return null
                }
                return xValue to yValue
            } catch (e: Exception) {
                // 可能存在 1/0 导致错误
                e.printStackTrace()
            }
            return null
        }
    }

    data class SwipeArg(
        val start: Position,
        val end: Position?,
        val duration: Long,
    ) {
        val isValid: Boolean
            get() = start.isValid && (end == null || end.isValid) && duration in 1..60_000L
    }

    data class IntegerMatcher(
        val minimum: Long?,
        val maximum: Long?,
        val include: List<Long>?,
        val exclude: List<Long>?,
    ) {
        fun match(value: Long?): Boolean {
            if (value == null) return false
            if (exclude?.contains(value) == true) return false
            if (include?.contains(value) == false) return false
            if (minimum != null && value < minimum) return false
            if (maximum != null && value > maximum) return false
            return true
        }
    }

    data class StringMatcher(
        val pattern: String?,
        val include: List<String>?,
        val exclude: List<String>?,
    ) {
        private val compiledPattern by lazy {
            pattern?.let { value -> runCatching { Regex(value) } }
        }

        fun match(value: String?): Boolean {
            if (value == null) return false
            if (exclude?.contains(value) == true) return false
            if (include?.contains(value) == false) return false
            val compiled = compiledPattern ?: return true
            return compiled.getOrNull()?.matches(value) == true
        }
    }


    sealed interface RawCommonProps {
        val actionCd: Long?
        val actionDelay: Long?
        val quickFind: Boolean?
        val fastQuery: Boolean?
        val matchRoot: Boolean?
        val matchDelay: Long?
        val matchTime: Long?
        val actionMaximum: Int?
        val resetMatch: String?
        val actionCdKey: Int?
        val actionMaximumKey: Int?
        val order: Int?
        val forcedTime: Long?
        val snapshotUrls: List<String>?
        val excludeSnapshotUrls: List<String>?
        val exampleUrls: List<String>?
        val priorityTime: Long?
        val priorityActionMaximum: Int?
    }

    sealed interface RawRuleProps : RawCommonProps {
        val name: String?
        val key: Int?
        val preKeys: List<Int>?
        val action: String?
        val position: Position?
        val swipeArg: SwipeArg?
        val matches: List<String>?
        val excludeMatches: List<String>?
        val anyMatches: List<String>?
        val excludeAllMatches: List<String>?
    }


    sealed interface RawGroupProps : RawCommonProps {
        val name: String
        val key: Int
        val desc: String?
        val enable: Boolean?
        val scopeKeys: List<Int>?
        val rules: List<RawRuleProps>

        val valid: Boolean
        val errorDesc: String?
        val allExampleUrls: List<String>
        val cacheMap: MutableMap<String, Selector?>
    }

    sealed interface RawAppRuleProps {
        val activityIds: List<String>?
        val excludeActivityIds: List<String>?

        val versionCode: IntegerMatcher?
        val versionName: StringMatcher?
    }

    sealed interface RawGlobalRuleProps {
        val matchAnyApp: Boolean?
        val matchSystemApp: Boolean?
        val matchLauncher: Boolean?
        val apps: List<RawGlobalApp>?
    }


    data class RawGlobalApp(
        val id: String,
        val enable: Boolean?,
        override val activityIds: List<String>?,
        override val excludeActivityIds: List<String>?,
        override val versionCode: IntegerMatcher?,
        override val versionName: StringMatcher?,
    ) : RawAppRuleProps


    data class RawGlobalGroup(
        override val name: String,
        override val key: Int,
        override val desc: String?,
        override val enable: Boolean?,
        override val scopeKeys: List<Int>?,
        override val actionCd: Long?,
        override val actionDelay: Long?,
        override val quickFind: Boolean?,
        override val fastQuery: Boolean?,
        override val matchRoot: Boolean?,
        override val matchDelay: Long?,
        override val matchTime: Long?,
        override val actionMaximum: Int?,
        override val resetMatch: String?,
        override val actionCdKey: Int?,
        override val actionMaximumKey: Int?,
        override val priorityTime: Long?,
        override val priorityActionMaximum: Int?,
        override val order: Int?,
        override val forcedTime: Long?,
        override val snapshotUrls: List<String>?,
        override val excludeSnapshotUrls: List<String>?,
        override val exampleUrls: List<String>?,
        override val matchAnyApp: Boolean?,
        override val matchSystemApp: Boolean?,
        override val matchLauncher: Boolean?,
        override val apps: List<RawGlobalApp>?,
        override val rules: List<RawGlobalRule>,
    ) : RawGroupProps, RawGlobalRuleProps {
        val appIdEnable by lazy {
            (apps ?: emptyList()).associate { a -> a.id to (a.enable ?: true) }
        }

        override val cacheMap by lazy { HashMap<String, Selector?>() }
        override val errorDesc by lazy { getErrorDesc() }
        override val valid by lazy { errorDesc == null }
        override val allExampleUrls by lazy {
            ((exampleUrls ?: emptyList()) + rules.flatMap { r ->
                r.exampleUrls ?: emptyList()
            }).distinct()
        }
    }


    data class RawGlobalRule(
        override val actionCd: Long?,
        override val actionDelay: Long?,
        override val quickFind: Boolean?,
        override val fastQuery: Boolean?,
        override val matchRoot: Boolean?,
        override val matchDelay: Long?,
        override val matchTime: Long?,
        override val actionMaximum: Int?,
        override val resetMatch: String?,
        override val actionCdKey: Int?,
        override val actionMaximumKey: Int?,
        override val priorityTime: Long?,
        override val priorityActionMaximum: Int?,
        override val order: Int?,
        override val forcedTime: Long?,
        override val snapshotUrls: List<String>?,
        override val excludeSnapshotUrls: List<String>?,
        override val exampleUrls: List<String>?,
        override val name: String?,
        override val key: Int?,
        override val preKeys: List<Int>?,
        override val action: String?,
        override val position: Position?,
        override val swipeArg: SwipeArg?,
        override val matches: List<String>?,
        override val excludeMatches: List<String>?,
        override val anyMatches: List<String>?,
        override val excludeAllMatches: List<String>?,
        override val matchAnyApp: Boolean?,
        override val matchSystemApp: Boolean?,
        override val matchLauncher: Boolean?,
        override val apps: List<RawGlobalApp>?
    ) : RawRuleProps, RawGlobalRuleProps

    data class RawAppGroup(
        override val name: String,
        override val key: Int,
        override val desc: String?,
        override val enable: Boolean?,
        override val scopeKeys: List<Int>?,
        override val actionCdKey: Int?,
        override val actionMaximumKey: Int?,
        override val actionCd: Long?,
        override val actionDelay: Long?,
        override val quickFind: Boolean?,
        override val fastQuery: Boolean?,
        override val matchRoot: Boolean?,
        override val actionMaximum: Int?,
        override val priorityTime: Long?,
        override val priorityActionMaximum: Int?,
        override val order: Int?,
        override val forcedTime: Long?,
        override val matchDelay: Long?,
        override val matchTime: Long?,
        override val resetMatch: String?,
        override val snapshotUrls: List<String>?,
        override val excludeSnapshotUrls: List<String>?,
        override val exampleUrls: List<String>?,
        override val activityIds: List<String>?,
        override val excludeActivityIds: List<String>?,
        override val rules: List<RawAppRule>,
        override val versionCode: IntegerMatcher?,
        override val versionName: StringMatcher?,
    ) : RawGroupProps, RawAppRuleProps {
        override val cacheMap by lazy { HashMap<String, Selector?>() }
        override val errorDesc by lazy { getErrorDesc() }
        override val valid by lazy { errorDesc == null }
        override val allExampleUrls by lazy {
            ((exampleUrls ?: emptyList()) + rules.flatMap { r ->
                r.exampleUrls ?: emptyList()
            }).distinct()
        }
    }

    data class RawAppRule(
        override val name: String?,
        override val key: Int?,
        override val preKeys: List<Int>?,
        override val action: String?,
        override val position: Position?,
        override val swipeArg: SwipeArg?,
        override val matches: List<String>?,
        override val excludeMatches: List<String>?,
        override val anyMatches: List<String>?,
        override val excludeAllMatches: List<String>?,

        override val actionCdKey: Int?,
        override val actionMaximumKey: Int?,
        override val actionCd: Long?,
        override val actionDelay: Long?,
        override val quickFind: Boolean?,
        override val fastQuery: Boolean?,
        override val matchRoot: Boolean?,
        override val actionMaximum: Int?,
        override val priorityTime: Long?,
        override val priorityActionMaximum: Int?,
        override val order: Int?,
        override val forcedTime: Long?,
        override val matchDelay: Long?,
        override val matchTime: Long?,
        override val resetMatch: String?,
        override val snapshotUrls: List<String>?,
        override val excludeSnapshotUrls: List<String>?,
        override val exampleUrls: List<String>?,

        override val activityIds: List<String>?,
        override val excludeActivityIds: List<String>?,

        override val versionCode: IntegerMatcher?,
        override val versionName: StringMatcher?,
    ) : RawRuleProps, RawAppRuleProps

    companion object {
        private val supportedActions = setOf(
            "click", "clickNode", "clickCenter",
            "longClick", "longClickNode", "longClickCenter",
            "back", "none", "swipe",
        )

        private fun RawGroupProps.getErrorDesc(): String? {
            if (rules.any { it.action != null && it.action !in supportedActions }) {
                return "不支持的规则动作"
            }
            if (rules.any { it.action == "swipe" && it.swipeArg?.isValid != true }) {
                return "滑动规则缺少有效的滑动参数"
            }
            if (rules.any { it.swipeArg?.isValid == false }) {
                return "非法滑动位置"
            }
            val allSelectorStrings = rules.map { r ->
                listOfNotNull(r.matches, r.excludeMatches, r.anyMatches, r.excludeAllMatches).flatten()
            }.flatten()

            val allSelector = allSelectorStrings.map { s ->
                try {
                    Selector.parse(s).apply {
                        cacheMap[s] = this
                    }
                } catch (e: Exception) {
                    cacheMap[s] = null
                    null
                }
            }

            allSelector.forEachIndexed { i, s ->
                if (s == null) {
                    return "非法选择器:${allSelectorStrings[i]}"
                }
            }
            allSelector.forEach { s ->
                s?.checkSelector()?.let { return it }
            }
            rules.forEach { r ->
                if (r.position?.isValid == false) {
                    return "非法位置:${r.position}"
                }
            }
            return null
        }

        private val expVars = arrayOf(
            "left",
            "top",
            "right",
            "bottom",
            "width",
            "height",
            "random"
        )

        private fun setVariables(exp: Expression, rect: Rect) {
            exp.setVariable("left", rect.left.toDouble())
            exp.setVariable("top", rect.top.toDouble())
            exp.setVariable("right", rect.right.toDouble())
            exp.setVariable("bottom", rect.bottom.toDouble())
            exp.setVariable("width", rect.width().toDouble())
            exp.setVariable("height", rect.height().toDouble())
            exp.setVariable("random", Math.random())
        }

        private fun getExpression(value: String?): Expression? {
            return if (value != null) {
                try {
                    ExpressionBuilder(value).variables(*expVars).build().apply {
                        expVars.forEach { v ->
                            // 预填充作 validate
                            setVariable(v, 0.0)
                        }
                    }.let { e ->
                        if (e.validate().isValid) {
                            e
                        } else {
                            null
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
            } else {
                null
            }
        }

        private fun readPosition(element: JsonElement?): Position? {
            return when (element) {
                JsonNull, null -> null
                is JsonObject -> {
                    Position(
                        left = element["left"]?.jsonPrimitive?.content,
                        bottom = element["bottom"]?.jsonPrimitive?.content,
                        top = element["top"]?.jsonPrimitive?.content,
                        right = element["right"]?.jsonPrimitive?.content,
                        x = element["x"]?.jsonPrimitive?.content,
                        y = element["y"]?.jsonPrimitive?.content,
                    )
                }

                else -> null
            }
        }

        private fun getPosition(jsonObject: JsonObject? = null): Position? =
            readPosition(jsonObject?.get("position"))

        private fun getSwipeArg(jsonObject: JsonObject? = null): SwipeArg? {
            val element = jsonObject?.get("swipeArg")
            if (element == null || element == JsonNull) return null
            if (element !is JsonObject) return null
            val start = readPosition(element["start"]) ?: return null
            val end = readPosition(element["end"])
            val duration = getLong(element, "duration") ?: return null
            return SwipeArg(start, end, duration)
        }

        private fun readIntegerMatcher(jsonObject: JsonObject?, key: String): IntegerMatcher? {
            return when (val element = jsonObject?.get(key)) {
                JsonNull, null -> null
                is JsonObject -> IntegerMatcher(
                    minimum = getLong(element, "minimum"),
                    maximum = getLong(element, "maximum"),
                    include = getLongIArray(element, "include"),
                    exclude = getLongIArray(element, "exclude"),
                )

                else -> error("Element $key is not an object")
            }
        }

        private fun readStringMatcher(jsonObject: JsonObject?, key: String): StringMatcher? {
            return when (val element = jsonObject?.get(key)) {
                JsonNull, null -> null
                is JsonObject -> StringMatcher(
                    pattern = getString(element, "pattern"),
                    include = getStringIArray(element, "include"),
                    exclude = getStringIArray(element, "exclude"),
                )

                else -> error("Element $key is not an object")
            }
        }

        private fun getCompatVersionCode(jsonObject: JsonObject?): IntegerMatcher? {
            readIntegerMatcher(jsonObject, "versionCode")?.let { return it }
            val include = getLongIArray(jsonObject, "versionCodes")
            val exclude = getLongIArray(jsonObject, "excludeVersionCodes")
            if (include != null || exclude != null) {
                return IntegerMatcher(null, null, include, exclude)
            }
            return null
        }

        private fun getCompatVersionName(jsonObject: JsonObject?): StringMatcher? {
            readStringMatcher(jsonObject, "versionName")?.let { return it }
            val include = getStringIArray(jsonObject, "versionNames")
            val exclude = getStringIArray(jsonObject, "excludeVersionNames")
            if (include != null || exclude != null) {
                return StringMatcher(null, include, exclude)
            }
            return null
        }

        private fun getStringIArray(
            jsonObject: JsonObject? = null, name: String
        ): List<String>? {
            return when (val element = jsonObject?.get(name)) {
                JsonNull, null -> null
                is JsonObject -> error("Element ${this::class} can not be object")
                is JsonArray -> element.map {
                    when (it) {
                        is JsonObject, is JsonArray, JsonNull -> error("Element ${this::class} is not a int")
                        is JsonPrimitive -> it.content
                    }
                }

                is JsonPrimitive -> listOf(element.content)
            }
        }

        private fun getIntIArray(jsonObject: JsonObject? = null, name: String): List<Int>? {
            return when (val element = jsonObject?.get(name)) {
                JsonNull, null -> null
                is JsonArray -> element.map {
                    when (it) {
                        is JsonObject, is JsonArray, JsonNull -> error("Element $it is not a int")
                        is JsonPrimitive -> it.int
                    }
                }

                is JsonPrimitive -> listOf(element.int)
                else -> error("Element $element is not a Array")
            }
        }

        private fun getLongIArray(jsonObject: JsonObject? = null, name: String): List<Long>? {
            return when (val element = jsonObject?.get(name)) {
                JsonNull, null -> null
                is JsonArray -> element.map {
                    when (it) {
                        is JsonObject, is JsonArray, JsonNull -> error("Element $it is not a int")
                        is JsonPrimitive -> it.long
                    }
                }

                is JsonPrimitive -> listOf(element.long)
                else -> error("Element $element is not a Array")
            }
        }

        private fun getString(jsonObject: JsonObject? = null, key: String): String? =
            when (val p = jsonObject?.get(key)) {
                JsonNull, null -> null
                is JsonPrimitive -> {
                    if (p.isString) {
                        p.content
                    } else {
                        error("Element $p is not a string")
                    }
                }

                else -> error("Element $p is not a string")
            }

        private fun getLong(jsonObject: JsonObject? = null, key: String): Long? =
            when (val p = jsonObject?.get(key)) {
                JsonNull, null -> null
                is JsonPrimitive -> {
                    p.long
                }

                else -> error("Element $p is not a long")
            }

        private fun getInt(jsonObject: JsonObject? = null, key: String): Int? =
            when (val p = jsonObject?.get(key)) {
                JsonNull, null -> null
                is JsonPrimitive -> {
                    p.int
                }

                else -> error("Element $p is not a int")
            }

        private fun getBoolean(jsonObject: JsonObject? = null, key: String): Boolean? =
            when (val p = jsonObject?.get(key)) {
                JsonNull, null -> null
                is JsonPrimitive -> {
                    p.boolean
                }

                else -> error("Element $p is not a boolean")
            }

        private fun jsonToRuleRaw(rulesRawJson: JsonElement): RawAppRule {
            val jsonObject = when (rulesRawJson) {
                JsonNull -> error("miss current rule")
                is JsonObject -> rulesRawJson
                is JsonPrimitive, is JsonArray -> JsonObject(mapOf("matches" to rulesRawJson))
            }
            return RawAppRule(
                activityIds = getStringIArray(jsonObject, "activityIds"),
                excludeActivityIds = getStringIArray(jsonObject, "excludeActivityIds"),
                matches = getStringIArray(jsonObject, "matches"),
                excludeMatches = getStringIArray(jsonObject, "excludeMatches"),
                anyMatches = getStringIArray(jsonObject, "anyMatches"),
                excludeAllMatches = getStringIArray(jsonObject, "excludeAllMatches"),
                key = getInt(jsonObject, "key"),
                name = getString(jsonObject, "name"),
                actionCd = getLong(jsonObject, "actionCd") ?: getLong(jsonObject, "cd"),
                actionDelay = getLong(jsonObject, "actionDelay") ?: getLong(jsonObject, "delay"),
                preKeys = getIntIArray(jsonObject, "preKeys"),
                action = getString(jsonObject, "action"),
                quickFind = getBoolean(jsonObject, "quickFind"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                resetMatch = getString(jsonObject, "resetMatch"),
                snapshotUrls = getStringIArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringIArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringIArray(jsonObject, "exampleUrls"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                order = getInt(jsonObject, "order"),
                versionCode = getCompatVersionCode(jsonObject),
                versionName = getCompatVersionName(jsonObject),
                position = getPosition(jsonObject),
                swipeArg = getSwipeArg(jsonObject),
                forcedTime = getLong(jsonObject, "forcedTime"),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
            )
        }


        private fun jsonToGroupRaw(groupRawJson: JsonElement, groupIndex: Int): RawAppGroup {
            val jsonObject = when (groupRawJson) {
                JsonNull -> error("group must not be null")
                is JsonObject -> groupRawJson
                is JsonPrimitive, is JsonArray -> JsonObject(mapOf("rules" to groupRawJson))
            }
            return RawAppGroup(
                activityIds = getStringIArray(jsonObject, "activityIds"),
                excludeActivityIds = getStringIArray(jsonObject, "excludeActivityIds"),
                actionCd = getLong(jsonObject, "actionCd") ?: getLong(jsonObject, "cd"),
                actionDelay = getLong(jsonObject, "actionDelay") ?: getLong(jsonObject, "delay"),
                name = getString(jsonObject, "name") ?: error("miss group name"),
                desc = getString(jsonObject, "desc"),
                enable = getBoolean(jsonObject, "enable"),
                key = getInt(jsonObject, "key") ?: groupIndex,
                rules = when (val rulesJson = jsonObject["rules"]) {
                    null, JsonNull -> emptyList()
                    is JsonPrimitive, is JsonObject -> JsonArray(listOf(rulesJson))
                    is JsonArray -> rulesJson
                }.map {
                    jsonToRuleRaw(it)
                },
                quickFind = getBoolean(jsonObject, "quickFind"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                resetMatch = getString(jsonObject, "resetMatch"),
                snapshotUrls = getStringIArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringIArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringIArray(jsonObject, "exampleUrls"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                order = getInt(jsonObject, "order"),
                forcedTime = getLong(jsonObject, "forcedTime"),
                scopeKeys = getIntIArray(jsonObject, "scopeKeys"),
                versionCode = getCompatVersionCode(jsonObject),
                versionName = getCompatVersionName(jsonObject),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
            )
        }

        private fun jsonToAppRaw(jsonObject: JsonObject, appIndex: Int): RawApp {
            return RawApp(
                id = getString(jsonObject, "id") ?: error("miss subscription.apps[$appIndex].id"),
                name = getString(jsonObject, "name"),
                groups = (when (val groupsJson = jsonObject["groups"]) {
                    null, JsonNull -> emptyList()
                    is JsonPrimitive, is JsonObject -> JsonArray(listOf(groupsJson))
                    is JsonArray -> groupsJson
                }).mapIndexed { index, jsonElement ->
                    jsonToGroupRaw(jsonElement, index)
                },
            )
        }


        private fun jsonToGlobalApp(jsonObject: JsonObject, index: Int): RawGlobalApp {
            return RawGlobalApp(
                id = getString(jsonObject, "id") ?: error("miss apps[$index].id"),
                enable = getBoolean(jsonObject, "enable"),
                activityIds = getStringIArray(jsonObject, "activityIds"),
                excludeActivityIds = getStringIArray(jsonObject, "excludeActivityIds"),
                versionCode = getCompatVersionCode(jsonObject),
                versionName = getCompatVersionName(jsonObject),
            )
        }

        private fun jsonToGlobalRule(jsonObject: JsonObject): RawGlobalRule {
            return RawGlobalRule(
                key = getInt(jsonObject, "key"),
                name = getString(jsonObject, "name"),
                actionCd = getLong(jsonObject, "actionCd"),
                actionDelay = getLong(jsonObject, "actionDelay"),
                quickFind = getBoolean(jsonObject, "quickFind"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                resetMatch = getString(jsonObject, "resetMatch"),
                snapshotUrls = getStringIArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringIArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringIArray(jsonObject, "exampleUrls"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                matchAnyApp = getBoolean(jsonObject, "matchAnyApp"),
                matchSystemApp = getBoolean(jsonObject, "matchSystemApp"),
                matchLauncher = getBoolean(jsonObject, "matchLauncher"),
                apps = jsonObject["apps"]?.jsonArray?.mapIndexed { index, jsonElement ->
                    jsonToGlobalApp(
                        jsonElement.jsonObject, index
                    )
                },
                action = getString(jsonObject, "action"),
                preKeys = getIntIArray(jsonObject, "preKeys"),
                excludeMatches = getStringIArray(jsonObject, "excludeMatches"),
                matches = getStringIArray(jsonObject, "matches"),
                anyMatches = getStringIArray(jsonObject, "anyMatches"),
                excludeAllMatches = getStringIArray(jsonObject, "excludeAllMatches"),
                order = getInt(jsonObject, "order"),
                forcedTime = getLong(jsonObject, "forcedTime"),
                position = getPosition(jsonObject),
                swipeArg = getSwipeArg(jsonObject),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
            )
        }

        private fun jsonToGlobalGroups(jsonObject: JsonObject, groupIndex: Int): RawGlobalGroup {
            return RawGlobalGroup(
                key = getInt(jsonObject, "key") ?: error("miss group[$groupIndex].key"),
                name = getString(jsonObject, "name") ?: error("miss group[$groupIndex].name"),
                desc = getString(jsonObject, "desc"),
                enable = getBoolean(jsonObject, "enable"),
                actionCd = getLong(jsonObject, "actionCd"),
                actionDelay = getLong(jsonObject, "actionDelay"),
                quickFind = getBoolean(jsonObject, "quickFind"),
                fastQuery = getBoolean(jsonObject, "fastQuery"),
                matchRoot = getBoolean(jsonObject, "matchRoot"),
                actionMaximum = getInt(jsonObject, "actionMaximum"),
                matchDelay = getLong(jsonObject, "matchDelay"),
                matchTime = getLong(jsonObject, "matchTime"),
                resetMatch = getString(jsonObject, "resetMatch"),
                snapshotUrls = getStringIArray(jsonObject, "snapshotUrls"),
                excludeSnapshotUrls = getStringIArray(jsonObject, "excludeSnapshotUrls"),
                exampleUrls = getStringIArray(jsonObject, "exampleUrls"),
                actionMaximumKey = getInt(jsonObject, "actionMaximumKey"),
                actionCdKey = getInt(jsonObject, "actionCdKey"),
                matchSystemApp = getBoolean(jsonObject, "matchSystemApp"),
                matchAnyApp = getBoolean(jsonObject, "matchAnyApp"),
                matchLauncher = getBoolean(jsonObject, "matchLauncher"),
                apps = jsonObject["apps"]?.jsonArray?.mapIndexed { index, jsonElement ->
                    jsonToGlobalApp(
                        jsonElement.jsonObject, index
                    )
                } ?: emptyList(),
                rules = jsonObject["rules"]?.jsonArray?.map { jsonElement ->
                    jsonToGlobalRule(jsonElement.jsonObject)
                } ?: emptyList(),
                order = getInt(jsonObject, "order"),
                scopeKeys = getIntIArray(jsonObject, "scopeKeys"),
                forcedTime = getLong(jsonObject, "forcedTime"),
                priorityTime = getLong(jsonObject, "priorityTime"),
                priorityActionMaximum = getInt(jsonObject, "priorityActionMaximum"),
            )
        }

        private fun jsonToSubscriptionRaw(rootJson: JsonObject): RawSubscription {
            return RawSubscription(id = getLong(rootJson, "id") ?: error("miss subscription.id"),
                name = getString(rootJson, "name") ?: error("miss subscription.name"),
                version = getInt(rootJson, "version") ?: error("miss subscription.version"),
                author = getString(rootJson, "author"),
                updateUrl = getString(rootJson, "updateUrl"),
                supportUri = getString(rootJson, "supportUri"),
                checkUpdateUrl = getString(rootJson, "checkUpdateUrl"),
                apps = (rootJson["apps"]?.jsonArray?.mapIndexed { index, jsonElement ->
                    jsonToAppRaw(
                        jsonElement.jsonObject, index
                    )
                } ?: emptyList()),
                categories = (rootJson["categories"]?.jsonArray?.mapIndexed { index, jsonElement ->
                    RawCategory(
                        key = getInt(jsonElement.jsonObject, "key")
                            ?: error("miss categories[$index].key"),
                        name = getString(jsonElement.jsonObject, "name")
                            ?: error("miss categories[$index].name"),
                        enable = getBoolean(jsonElement.jsonObject, "enable"),
                    )
                } ?: emptyList()),
                globalGroups = (rootJson["globalGroups"]?.jsonArray?.mapIndexed { index, jsonElement ->
                    jsonToGlobalGroups(jsonElement.jsonObject, index)
                } ?: emptyList()))
        }

        private fun <T> List<T>.findDuplicatedItem(predicate: (T) -> Any?): T? {
            forEach { v ->
                val key = predicate(v)
                if (key != null && any { v2 -> v2 !== v && predicate(v2) == key }) {
                    return v
                }
            }
            return null
        }

        fun parse(source: String, json5: Boolean = true): RawSubscription {
            val element =
                if (json5) Json5.parseToJson5Element(source) else Json.parseToJsonElement(source)
            val subscription = jsonToSubscriptionRaw(element.jsonObject)
            subscription.categories.findDuplicatedItem { v -> v.key }?.let { v ->
                error("id=${subscription.id}, duplicated category: key=${v.key}")
            }
            subscription.globalGroups.findDuplicatedItem { v -> v.key }?.let { v ->
                error("id=${subscription.id}, duplicated global group: key=${v.key}")
            }
            subscription.globalGroups.forEach { g ->
                g.rules.findDuplicatedItem { v -> v.key }?.let { v ->
                    error("id=${subscription.id}, duplicated global rule: key=${v.key}, groupKey=${g.key}")
                }
            }
            subscription.apps.findDuplicatedItem { v -> v.id }?.let { v ->
                error("id=${subscription.id}, duplicated app: ${v.id}")
            }
            subscription.apps.forEach { a ->
                a.groups.findDuplicatedItem { v -> v.key }?.let { v ->
                    error("id=${subscription.id}, duplicated app group: key=${v.key}, appId=${a.id}")
                }
                a.groups.forEach { g ->
                    g.rules.findDuplicatedItem { v -> v.key }?.let { v ->
                        error("id=${subscription.id}, duplicated app rule: key=${v.key}, groupKey=${g.key}, appId=${a.id}")
                    }
                }
            }
            return subscription
        }

        fun parseApp(jsonObject: JsonObject): RawApp {
            val a = jsonToAppRaw(jsonObject, 0)
            a.groups.findDuplicatedItem { v -> v.key }?.let { v ->
                error("duplicated app group: key=${v.key}")
            }
            a.groups.forEach { g ->
                g.rules.findDuplicatedItem { v -> v.key }?.let { v ->
                    error("duplicated app rule: key=${v.key}, groupKey=${g.key}")
                }
            }
            return a
        }

        fun parseRawApp(source: String): RawApp {
            return parseApp(Json5.parseToJson5Element(source).jsonObject)
        }

        fun parseGroup(jsonObject: JsonObject): RawAppGroup {
            val g = jsonToGroupRaw(jsonObject, 0)
            g.rules.findDuplicatedItem { v -> v.key }?.let { v ->
                error("duplicated app rule: key=${v.key}")
            }
            return g
        }

        fun parseRawGroup(source: String): RawAppGroup {
            return parseGroup(Json5.parseToJson5Element(source).jsonObject)
        }

        fun parseRawGlobalGroup(source: String): RawGlobalGroup {
            val g = jsonToGlobalGroups(Json5.parseToJson5Element(source).jsonObject, 0)
            g.rules.findDuplicatedItem { v -> v.key }?.let { v ->
                error("duplicated global rule: key=${v.key}")
            }
            return g
        }
    }
}
