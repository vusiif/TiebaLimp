package com.huanchengfly.tieba.post.utils

import com.google.gson.reflect.TypeToken
import com.huanchengfly.tieba.post.models.database.Block
import java.util.concurrent.atomic.AtomicInteger

object BlockFilterUtil {
    const val MAX_REGEX_LENGTH = 200
    private const val MAX_GROUP_NESTING_DEPTH = 10
    private const val MAX_QUANTIFIER_BOUND = 100
    private const val MAX_UNBOUNDED_WILDCARDS_PER_BRANCH = 2
    private const val DEFAULT_REGEX_MAX_CHAR_ACCESS = 200_000
    private const val DEFAULT_REGEX_TIMEOUT_MS = 50L

    private class RegexStepBudgetExceededException : RuntimeException()

    internal class BoundedCharSequence(
        private val delegate: CharSequence,
        private val maxCharAccess: Int = DEFAULT_REGEX_MAX_CHAR_ACCESS,
        private val deadlineNanos: Long = System.nanoTime() + DEFAULT_REGEX_TIMEOUT_MS * 1_000_000L,
        private val sharedAccessCount: AtomicInteger = AtomicInteger(0),
    ) : CharSequence {
        override val length: Int
            get() = delegate.length

        override fun get(index: Int): Char {
            val count = sharedAccessCount.incrementAndGet()
            if (count > maxCharAccess) {
                throw RegexStepBudgetExceededException()
            }
            if ((count and 0x3FF) == 0 && System.nanoTime() > deadlineNanos) {
                throw RegexStepBudgetExceededException()
            }
            return delegate[index]
        }

        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence {
            return BoundedCharSequence(
                delegate = delegate.subSequence(startIndex, endIndex),
                maxCharAccess = maxCharAccess,
                deadlineNanos = deadlineNanos,
                sharedAccessCount = sharedAccessCount,
            )
        }

        override fun toString(): String = delegate.toString()
    }

    fun safeContainsMatchIn(
        regex: Regex,
        input: CharSequence,
        maxCharAccess: Int = DEFAULT_REGEX_MAX_CHAR_ACCESS,
        timeoutMs: Long = DEFAULT_REGEX_TIMEOUT_MS,
    ): Boolean {
        val deadlineNanos = System.nanoTime() + timeoutMs.coerceAtLeast(1L) * 1_000_000L
        val bounded = BoundedCharSequence(
            delegate = input,
            maxCharAccess = maxCharAccess.coerceAtLeast(1),
            deadlineNanos = deadlineNanos,
        )
        return try {
            regex.containsMatchIn(bounded)
        } catch (_: RegexStepBudgetExceededException) {
            false
        } catch (_: StackOverflowError) {
            false
        }
    }

    sealed interface RuleValidationResult {
        data object Valid : RuleValidationResult
        data class Invalid(val reason: String) : RuleValidationResult
    }

    private data class QuantifierParseResult(
        val nextIndex: Int,
        val isRepeating: Boolean,
        val isVariable: Boolean,
        val isUnbounded: Boolean,
        val isDangerous: Boolean = false,
    )

    private class GroupFrame(
        val isLookaround: Boolean = false,
    ) {
        var hasVariableOrRepeatingQuantifier: Boolean = false
        var hasBackref: Boolean = false
        val alternatives: MutableList<StringBuilder> = mutableListOf(StringBuilder())
        var currentBranchWildcards: Int = 0
        var maxBranchWildcards: Int = 0
        var prevUnboundedFirstCharSet: FirstCharSet? = null
        var atomCountInCurrentBranch: Int = 0

        fun finishBranch() {
            if (currentBranchWildcards > maxBranchWildcards) {
                maxBranchWildcards = currentBranchWildcards
            }
        }

        fun singleUnboundedWildcardFirstCharSet(): FirstCharSet? =
            if (alternatives.size == 1 && atomCountInCurrentBranch == 1) prevUnboundedFirstCharSet else null
    }

    private data class FirstCharSet(
        val chars: Set<Char> = emptySet(),
        val matchesAny: Boolean = false,
        val matchesNonAscii: Boolean = false,
    ) {
        private fun hasNonAsciiChar(): Boolean =
            matchesNonAscii || chars.any { it.code < 32 || it.code > 126 }

        fun intersects(other: FirstCharSet): Boolean {
            if (matchesAny || other.matchesAny) return true
            if ((matchesNonAscii && other.hasNonAsciiChar()) ||
                (other.matchesNonAscii && hasNonAsciiChar())
            ) {
                return true
            }
            return chars.any { it in other.chars }
        }
    }

    fun isDangerousRegexPattern(pattern: String?): Boolean {
        if (pattern.isNullOrBlank()) return false
        if (pattern.length > MAX_REGEX_LENGTH) return true

        val stack = ArrayDeque<GroupFrame>()
        stack.addLast(GroupFrame())

        var i = 0
        val n = pattern.length

        while (i < n) {
            val frame = stack.last()
            val ch = pattern[i]

            when (ch) {
                '\\' -> {
                    if (i + 1 >= n) {
                        i++
                        continue
                    }
                    val esc = pattern[i + 1]
                    val tokenStart = i
                    i += 2
                    when (esc) {
                        'Q' -> {
                            val endQuote = pattern.indexOf("\\E", i)
                            i = if (endQuote >= 0) endQuote + 2 else n
                        }
                        'p', 'P' -> {
                            if (i < n && pattern[i] == '{') {
                                val closeBrace = pattern.indexOf('}', i + 1)
                                if (closeBrace > i) i = closeBrace + 1
                            }
                        }
                        'x' -> {
                            if (i < n && pattern[i] == '{') {
                                val closeBrace = pattern.indexOf('}', i + 1)
                                if (closeBrace > i) i = closeBrace + 1
                            } else if (i + 2 <= n) {
                                i += 2
                            }
                        }
                        'u' -> {
                            if (i + 4 <= n) {
                                i += 4
                            }
                        }
                    }
                    val tokenEndBeforeQuantifier = i
                    val isBackref = esc in '1'..'9'
                    if (isBackref) {
                        frame.hasBackref = true
                    }

                    val q = parseQuantifier(pattern, i)
                    if (q != null) {
                        if (q.isDangerous) return true
                        if (isBackref && (q.isRepeating || q.isVariable)) return true
                        if (q.isVariable || q.isUnbounded) {
                            frame.hasVariableOrRepeatingQuantifier = true
                        }
                        i = q.nextIndex
                        if (isBroadEscapeClass(esc) && q.isUnbounded) {
                            val atomFirstSet = computeFirstCharSet(
                                pattern.substring(tokenStart, tokenEndBeforeQuantifier)
                            )
                            if (frame.prevUnboundedFirstCharSet?.intersects(atomFirstSet) == true) return true
                            frame.currentBranchWildcards++
                            if (frame.currentBranchWildcards > MAX_UNBOUNDED_WILDCARDS_PER_BRANCH) return true
                            frame.prevUnboundedFirstCharSet = atomFirstSet
                        } else {
                            frame.prevUnboundedFirstCharSet = null
                        }
                    } else {
                        frame.prevUnboundedFirstCharSet = null
                    }

                    frame.alternatives.last().append(pattern, tokenStart, i)
                    frame.atomCountInCurrentBranch++
                }

                '[' -> {
                    val tokenStart = i
                    val closeIdx = findCharClassEnd(pattern, i)
                    if (closeIdx < 0) {
                        // Unclosed character class; let Regex compiler report syntax error
                        return false
                    }
                    val tokenEndBeforeQuantifier = closeIdx + 1
                    i = tokenEndBeforeQuantifier

                    val q = parseQuantifier(pattern, i)
                    if (q != null) {
                        if (q.isDangerous) return true
                        if (q.isVariable || q.isUnbounded) {
                            frame.hasVariableOrRepeatingQuantifier = true
                        }
                        i = q.nextIndex
                        if (q.isUnbounded) {
                            val atomFirstSet = computeFirstCharSet(
                                pattern.substring(tokenStart, tokenEndBeforeQuantifier)
                            )
                            if (frame.prevUnboundedFirstCharSet?.intersects(atomFirstSet) == true) return true
                            frame.currentBranchWildcards++
                            if (frame.currentBranchWildcards > MAX_UNBOUNDED_WILDCARDS_PER_BRANCH) return true
                            frame.prevUnboundedFirstCharSet = atomFirstSet
                        } else {
                            frame.prevUnboundedFirstCharSet = null
                        }
                    } else {
                        frame.prevUnboundedFirstCharSet = null
                    }

                    frame.alternatives.last().append(pattern, tokenStart, i)
                    frame.atomCountInCurrentBranch++
                }

                '(' -> {
                    if (i + 1 < n && pattern[i + 1] == '?') {
                        val inlineFlagEnd = trySkipStandaloneInlineFlags(pattern, i)
                        if (inlineFlagEnd > i) {
                            i = inlineFlagEnd
                            continue
                        }
                    }
                    val (contentStart, isLookaround) = skipGroupPrefix(pattern, i)
                    stack.addLast(GroupFrame(isLookaround = isLookaround))
                    if (stack.size - 1 > MAX_GROUP_NESTING_DEPTH) return true
                    i = contentStart
                }

                '|' -> {
                    frame.finishBranch()
                    frame.alternatives.add(StringBuilder())
                    frame.currentBranchWildcards = 0
                    frame.prevUnboundedFirstCharSet = null
                    frame.atomCountInCurrentBranch = 0
                    i++
                }

                ')' -> {
                    if (stack.size <= 1) {
                        i++
                        continue
                    }
                    val closed = stack.removeLast()
                    closed.finishBranch()
                    val parent = stack.last()
                    i++

                    val qStart = i
                    val q = parseQuantifier(pattern, i)
                    if (q != null) {
                        if (q.isDangerous) return true
                        i = q.nextIndex
                    }

                    val groupIsRepeating = q != null && q.isRepeating
                    if (groupIsRepeating) {
                        if (closed.hasVariableOrRepeatingQuantifier) return true
                        if (closed.hasBackref) return true
                        val branches = closed.alternatives.map { it.toString() }
                        if (branches.any { it.isEmpty() }) return true
                        if (branches.size >= 2 && hasOverlappingAlternatives(branches)) return true
                        parent.hasVariableOrRepeatingQuantifier = true
                    } else {
                        if (closed.hasVariableOrRepeatingQuantifier || (q != null && (q.isVariable || q.isUnbounded))) {
                            parent.hasVariableOrRepeatingQuantifier = true
                        }
                        if (closed.hasBackref) {
                            parent.hasBackref = true
                        }
                    }

                    if (!closed.isLookaround) {
                        val wildcardGroupSet = closed.singleUnboundedWildcardFirstCharSet()
                        if (wildcardGroupSet != null &&
                            parent.prevUnboundedFirstCharSet?.intersects(wildcardGroupSet) == true
                        ) {
                            return true
                        }
                        if (closed.maxBranchWildcards > 0) {
                            parent.currentBranchWildcards += closed.maxBranchWildcards
                            if (parent.currentBranchWildcards > MAX_UNBOUNDED_WILDCARDS_PER_BRANCH) {
                                return true
                            }
                        } else if (q != null && q.isUnbounded) {
                            parent.currentBranchWildcards++
                            if (parent.currentBranchWildcards > MAX_UNBOUNDED_WILDCARDS_PER_BRANCH) {
                                return true
                            }
                        }
                        parent.prevUnboundedFirstCharSet = wildcardGroupSet
                    }

                    val parentAlt = parent.alternatives.last()
                    parentAlt.append('(')
                    closed.alternatives.forEachIndexed { idx, sb ->
                        if (idx > 0) parentAlt.append('|')
                        parentAlt.append(sb)
                    }
                    parentAlt.append(')')
                    if (q != null) {
                        parentAlt.append(pattern, qStart, i)
                    }
                    parent.atomCountInCurrentBranch++
                }

                '*', '+' -> {
                    // Dangling or stacked quantifier without a preceding atom
                    return true
                }

                else -> {
                    val tokenStart = i
                    val isDot = (ch == '.')
                    i++

                    val q = parseQuantifier(pattern, i)
                    if (q != null) {
                        if (q.isDangerous) return true
                        if (q.isVariable || q.isUnbounded) {
                            frame.hasVariableOrRepeatingQuantifier = true
                        }
                        i = q.nextIndex
                        if (isDot && q.isUnbounded) {
                            val atomFirstSet = FirstCharSet(matchesAny = true)
                            if (frame.prevUnboundedFirstCharSet?.intersects(atomFirstSet) == true) return true
                            frame.currentBranchWildcards++
                            if (frame.currentBranchWildcards > MAX_UNBOUNDED_WILDCARDS_PER_BRANCH) return true
                            frame.prevUnboundedFirstCharSet = atomFirstSet
                        } else {
                            frame.prevUnboundedFirstCharSet = null
                        }
                    } else {
                        frame.prevUnboundedFirstCharSet = null
                    }

                    frame.alternatives.last().append(pattern, tokenStart, i)
                    frame.atomCountInCurrentBranch++
                }
            }
        }

        return false
    }

    private fun parseQuantifier(pattern: String, start: Int): QuantifierParseResult? {
        if (start >= pattern.length) return null
        val ch = pattern[start]
        var end: Int
        val isRepeating: Boolean
        val isVariable: Boolean
        val isUnbounded: Boolean

        when (ch) {
            '*' -> {
                end = start + 1
                isRepeating = true
                isVariable = true
                isUnbounded = true
            }
            '+' -> {
                end = start + 1
                isRepeating = true
                isVariable = true
                isUnbounded = true
            }
            '?' -> {
                end = start + 1
                isRepeating = false
                isVariable = true
                isUnbounded = false
            }
            '{' -> {
                val parsed = parseBraceQuantifier(pattern, start) ?: return null
                if (parsed.isDangerous) return parsed
                end = parsed.nextIndex
                isRepeating = parsed.isRepeating
                isVariable = parsed.isVariable
                isUnbounded = parsed.isUnbounded
            }
            else -> return null
        }

        // Allow a single lazy modifier '?' (e.g. *?, +?, {1,5}?)
        if (end < pattern.length && pattern[end] == '?') {
            end++
        }

        // Reject stacked quantifiers (including possessive ++, *+, +*, {m,n}+, +?+, etc.)
        if (end < pattern.length) {
            val next = pattern[end]
            if (next == '+' || next == '*' || (next == '{' && parseBraceQuantifier(pattern, end) != null)) {
                return QuantifierParseResult(
                    nextIndex = end + 1,
                    isRepeating = true,
                    isVariable = true,
                    isUnbounded = true,
                    isDangerous = true,
                )
            }
        }

        return QuantifierParseResult(
            nextIndex = end,
            isRepeating = isRepeating,
            isVariable = isVariable,
            isUnbounded = isUnbounded,
        )
    }

    private fun parseBraceQuantifier(pattern: String, start: Int): QuantifierParseResult? {
        val n = pattern.length
        var idx = start + 1
        val minStart = idx
        while (idx < n && pattern[idx].isDigit()) idx++
        if (idx == minStart || idx >= n) return null

        val min = pattern.substring(minStart, idx).toIntOrNull()
            ?: return QuantifierParseResult(idx, true, true, true, isDangerous = true)

        if (pattern[idx] == '}') {
            if (min > MAX_QUANTIFIER_BOUND) {
                return QuantifierParseResult(idx + 1, true, false, false, isDangerous = true)
            }
            return QuantifierParseResult(
                nextIndex = idx + 1,
                isRepeating = min > 1,
                isVariable = false,
                isUnbounded = false,
            )
        }

        if (pattern[idx] != ',') return null
        idx++
        val maxStart = idx
        while (idx < n && pattern[idx].isDigit()) idx++
        if (idx >= n || pattern[idx] != '}') return null

        if (idx == maxStart) {
            // Unbounded {m,}
            if (min > MAX_QUANTIFIER_BOUND) {
                return QuantifierParseResult(idx + 1, true, true, true, isDangerous = true)
            }
            return QuantifierParseResult(
                nextIndex = idx + 1,
                isRepeating = true,
                isVariable = true,
                isUnbounded = true,
            )
        }

        val max = pattern.substring(maxStart, idx).toIntOrNull()
            ?: return QuantifierParseResult(idx + 1, true, true, true, isDangerous = true)
        if (min > MAX_QUANTIFIER_BOUND || max > MAX_QUANTIFIER_BOUND) {
            return QuantifierParseResult(idx + 1, true, true, false, isDangerous = true)
        }
        return QuantifierParseResult(
            nextIndex = idx + 1,
            isRepeating = max > 1,
            isVariable = max != min,
            isUnbounded = false,
        )
    }

    private fun findCharClassEnd(pattern: String, openBracketIndex: Int): Int {
        var i = openBracketIndex + 1
        if (i < pattern.length && pattern[i] == '^') i++
        if (i < pattern.length && pattern[i] == ']') i++
        while (i < pattern.length) {
            when (pattern[i]) {
                '\\' -> i += 2
                ']' -> return i
                else -> i++
            }
        }
        return -1
    }

    private fun isBroadEscapeClass(esc: Char): Boolean {
        return esc in "wdsWDSpPhHvV"
    }

    private fun hasOpaqueOrUnicodeEscape(classBody: String): Boolean {
        var idx = 0
        val len = classBody.length
        while (idx < len) {
            when (classBody[idx]) {
                '\\' -> {
                    if (idx + 1 >= len) return true
                    val esc = classBody[idx + 1]
                    if (esc in "xuQpPNcDWSVH" || esc in '0'..'7') {
                        return true
                    }
                    idx += 2
                }
                '[' -> return true
                else -> idx++
            }
        }
        return false
    }

    private fun trySkipStandaloneInlineFlags(pattern: String, openParen: Int): Int {
        var idx = openParen + 2
        if (idx >= pattern.length) return openParen
        val flagStart = idx
        while (idx < pattern.length && pattern[idx] in "idmsuxU-") {
            idx++
        }
        return if (idx > flagStart && idx < pattern.length && pattern[idx] == ')') {
            idx + 1
        } else {
            openParen
        }
    }

    private fun skipGroupPrefix(pattern: String, openParen: Int): Pair<Int, Boolean> {
        val n = pattern.length
        if (openParen + 1 >= n || pattern[openParen + 1] != '?') {
            return (openParen + 1) to false
        }
        var idx = openParen + 2
        if (idx >= n) return idx to false
        return when (pattern[idx]) {
            ':' -> (idx + 1) to false
            '=', '!' -> (idx + 1) to true
            '<' -> {
                if (idx + 1 < n && (pattern[idx + 1] == '=' || pattern[idx + 1] == '!')) {
                    (idx + 2) to true
                } else {
                    val closeAngle = pattern.indexOf('>', idx + 1)
                    if (closeAngle > idx) (closeAngle + 1) to false else (idx + 1) to false
                }
            }
            else -> {
                // Scoped inline flags like (?i:...)
                while (idx < n && pattern[idx] in "idmsuxU-") idx++
                if (idx < n && pattern[idx] == ':') (idx + 1) to false else (openParen + 1) to false
            }
        }
    }

    private fun hasOverlappingAlternatives(branches: List<String>): Boolean {
        val normalized = branches.map { it.trim() }
        val isPlain = normalized.map { isPlainLiteral(it) }
        val firstSets = arrayOfNulls<FirstCharSet>(normalized.size)

        for (i in normalized.indices) {
            val a = normalized[i]
            if (a.isEmpty()) return true
            for (j in i + 1 until normalized.size) {
                val b = normalized[j]
                if (b.isEmpty()) return true
                if (isPlain[i] && isPlain[j]) {
                    val la = a.lowercase()
                    val lb = b.lowercase()
                    if (la == lb || la.startsWith(lb) || lb.startsWith(la)) {
                        return true
                    }
                } else {
                    val setA = firstSets[i] ?: computeFirstCharSet(a).also { firstSets[i] = it }
                    val setB = firstSets[j] ?: computeFirstCharSet(b).also { firstSets[j] = it }
                    if (setA.intersects(setB)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun isPlainLiteral(branch: String): Boolean {
        for (c in branch) {
            if (c in ".\\[]()*+?{}^$") return false
        }
        return true
    }

    private fun computeFirstCharSet(branch: String): FirstCharSet {
        if (branch.isEmpty()) return FirstCharSet(matchesAny = true)
        return when (val ch = branch[0]) {
            '.', '^', '$' -> FirstCharSet(matchesAny = true)
            '\\' -> {
                if (branch.length < 2) return FirstCharSet(matchesAny = true)
                when (val esc = branch[1]) {
                    'd' -> FirstCharSet(('0'..'9').toSet())
                    'w' -> FirstCharSet((('a'..'z') + ('A'..'Z') + ('0'..'9') + '_').toSet())
                    's' -> FirstCharSet(setOf(' ', '\t', '\n', '\r'))
                    't' -> FirstCharSet(setOf('\t'))
                    'n' -> FirstCharSet(setOf('\n'))
                    'r' -> FirstCharSet(setOf('\r'))
                    'D', 'W', 'S',
                    'x', 'u', 'Q', 'E', 'p', 'P', 'N', 'R', 'X', 'h', 'H', 'v', 'V', 'c',
                    in '0'..'9', 'k', 'b', 'B', 'A', 'G', 'Z', 'z' -> FirstCharSet(matchesAny = true)
                    else -> FirstCharSet(setOf(esc.lowercaseChar(), esc.uppercaseChar()))
                }
            }
            '[' -> {
                val end = findCharClassEnd(branch, 0)
                if (end < 0) return FirstCharSet(matchesAny = true)
                val classBody = branch.substring(1, end)
                if (hasOpaqueOrUnicodeEscape(classBody)) {
                    return FirstCharSet(matchesAny = true)
                }
                val hasNonAscii = classBody.startsWith("^") ||
                    classBody.any { it.code < 32 || it.code > 126 }
                val token = branch.substring(0, end + 1)
                val regex = runCatching { Regex(token, RegexOption.IGNORE_CASE) }.getOrNull()
                    ?: return FirstCharSet(matchesAny = true)
                val matched = mutableSetOf<Char>()
                for (c in listOf('\t', '\n', '\r')) {
                    if (regex.matches(c.toString())) {
                        matched.add(c)
                    }
                }
                for (code in 32..126) {
                    val c = code.toChar()
                    if (regex.matches(c.toString())) {
                        matched.add(c.lowercaseChar())
                        matched.add(c.uppercaseChar())
                    }
                }
                if (matched.isEmpty()) {
                    FirstCharSet(matchesAny = true)
                } else {
                    FirstCharSet(chars = matched, matchesNonAscii = hasNonAscii)
                }
            }
            '(' -> FirstCharSet(matchesAny = true)
            else -> FirstCharSet(setOf(ch.lowercaseChar(), ch.uppercaseChar()))
        }
    }

    fun validateRegexPattern(pattern: String?): RuleValidationResult {
        val trimmed = pattern?.trim()
        if (trimmed.isNullOrBlank()) {
            return RuleValidationResult.Invalid("正则表达式不能为空")
        }
        if (trimmed.length > MAX_REGEX_LENGTH) {
            return RuleValidationResult.Invalid("正则表达式长度不能超过 $MAX_REGEX_LENGTH 个字符")
        }
        if (isDangerousRegexPattern(trimmed)) {
            return RuleValidationResult.Invalid("正则表达式存在高回溯风险（ReDoS），请简化后重试")
        }
        val syntaxError = runCatching { Regex(trimmed) }.exceptionOrNull()
        if (syntaxError != null) {
            return RuleValidationResult.Invalid("正则表达式语法错误: ${syntaxError.message.orEmpty()}")
        }
        return RuleValidationResult.Valid
    }

    fun normalizeBlock(block: Block): Block {
        val normalizedForum = block.forum?.trim()?.ifEmpty { null }
        val normalizedUsername = block.username?.trim()?.ifEmpty { null }
        val normalizedUid = block.uid?.trim()?.ifEmpty { null }
        val normalizedPattern = block.pattern?.trim()?.ifEmpty { null }
        val normalizedIpRegion = block.ipRegion?.let { normalizeIpAddress(it) }?.ifEmpty { null }
        return block.copy(
            username = normalizedUsername,
            uid = normalizedUid,
            pattern = normalizedPattern,
            ipRegion = normalizedIpRegion,
            forum = normalizedForum,
        )
    }

    fun validateBlockRule(block: Block): RuleValidationResult {
        if (block.category != Block.CATEGORY_BLACK_LIST && block.category != Block.CATEGORY_WHITE_LIST) {
            return RuleValidationResult.Invalid("无效的规则分类")
        }
        return when (block.type) {
            Block.TYPE_KEYWORD -> {
                val rawKeywords = block.keywords
                if (rawKeywords.isNullOrBlank() || rawKeywords == "[]") {
                    RuleValidationResult.Invalid("关键词不能为空")
                } else {
                    val listType = object : TypeToken<List<String?>>() {}.type
                    val parsed = runCatching {
                        GsonUtil.getGson().fromJson<List<String?>>(rawKeywords, listType)
                    }.getOrNull()
                    if (parsed == null || parsed.isEmpty() || parsed.any { it.isNullOrBlank() }) {
                        RuleValidationResult.Invalid("关键词不能为空")
                    } else {
                        RuleValidationResult.Valid
                    }
                }
            }
            Block.TYPE_USER -> {
                if (block.username.isNullOrBlank() && block.uid.isNullOrBlank()) {
                    RuleValidationResult.Invalid("用户名与 UID 至少填写一项")
                } else {
                    RuleValidationResult.Valid
                }
            }
            Block.TYPE_REGEX -> validateRegexPattern(block.pattern)
            Block.TYPE_USER_LEVEL -> {
                if (block.minLevel !in 1..18) {
                    RuleValidationResult.Invalid("等级门限必须在 1~18 之间")
                } else {
                    RuleValidationResult.Valid
                }
            }
            Block.TYPE_IP_REGION -> {
                if (block.ipRegion.isNullOrBlank()) {
                    RuleValidationResult.Invalid("IP 属地不能为空")
                } else {
                    RuleValidationResult.Valid
                }
            }
            else -> RuleValidationResult.Invalid("无效的规则类型")
        }
    }

    fun normalizeIpAddress(ip: String?): String {
        if (ip.isNullOrBlank()) return ""
        return ip
            .trim()
            .removePrefix("IP属地:")
            .removePrefix("IP属地：")
            .removePrefix("IP属地")
            .trim()
    }

    fun matchesForumScope(ruleForum: String?, currentForum: String?): Boolean {
        if (ruleForum.isNullOrBlank()) return true
        if (currentForum.isNullOrBlank()) return false
        return ruleForum.trim().equals(currentForum.trim(), ignoreCase = true)
    }
}
