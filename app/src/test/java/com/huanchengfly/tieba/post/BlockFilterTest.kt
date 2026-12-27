package com.huanchengfly.tieba.post

import com.huanchengfly.tieba.post.models.database.Block
import com.huanchengfly.tieba.post.utils.BlockFilterUtil
import com.huanchengfly.tieba.post.utils.BlockManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockFilterTest {
    @Test
    fun normalizeIpAddress_handlesPrefixesAndTrimming() {
        assertEquals("北京", BlockManager.normalizeIpAddress("IP属地:北京"))
        assertEquals("广东", BlockManager.normalizeIpAddress("IP属地：广东"))
        assertEquals("海外", BlockManager.normalizeIpAddress("IP属地 海外"))
        assertEquals("上海", BlockManager.normalizeIpAddress("上海"))
        assertEquals("", BlockManager.normalizeIpAddress(null))
        assertEquals("", BlockManager.normalizeIpAddress("   "))
    }

    @Test
    fun validateRegexPattern_enforcesSyntaxLengthAndSafety() {
        assertTrue(
            BlockFilterUtil.validateRegexPattern("^(广告|推广|兼职).*") is
                BlockFilterUtil.RuleValidationResult.Valid
        )
        assertTrue(
            BlockFilterUtil.validateRegexPattern(null) is
                BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateRegexPattern("   ") is
                BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateRegexPattern("a".repeat(BlockFilterUtil.MAX_REGEX_LENGTH + 1)) is
                BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateRegexPattern("(a+)+") is
                BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateRegexPattern("(unclosed") is
                BlockFilterUtil.RuleValidationResult.Invalid
        )
    }

    @Test
    fun safeContainsMatchIn_matchesNormalInputAndBoundsBacktracking() {
        val spamRegex = Regex("^(广告|推广|兼职).*", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
        assertTrue(BlockFilterUtil.safeContainsMatchIn(spamRegex, "广告兼职日结"))
        assertFalse(BlockFilterUtil.safeContainsMatchIn(spamRegex, "正常讨论帖子"))

        val evilRegex = Regex("(a+)+b")
        val adversarialInput = "a".repeat(30) + "c"
        assertFalse(
            BlockFilterUtil.safeContainsMatchIn(
                regex = evilRegex,
                input = adversarialInput,
                maxCharAccess = 10_000,
                timeoutMs = 50L,
            )
        )
    }

    @Test
    fun matchesForumScope_validatesScopingCorrectly() {
        // Global rules (null or blank forum) match everything
        assertTrue(BlockManager.matchesForumScope(null, "孙笑川"))
        assertTrue(BlockManager.matchesForumScope("", "显卡"))
        assertTrue(BlockManager.matchesForumScope("   ", null))

        // Forum specific rules
        assertTrue(BlockManager.matchesForumScope("孙笑川", "孙笑川"))
        assertTrue(BlockManager.matchesForumScope("孙笑川", " 孙笑川 "))
        assertTrue(BlockManager.matchesForumScope("GPU", "gpu"))
        assertFalse(BlockManager.matchesForumScope("孙笑川", "显卡"))

        // Unspecified current forum must NOT match forum-specific rule
        assertFalse(BlockManager.matchesForumScope("孙笑川", null))
        assertFalse(BlockManager.matchesForumScope("孙笑川", ""))
        assertFalse(BlockManager.matchesForumScope("孙笑川", "   "))
    }

    @Test
    fun isDangerousRegexPattern_detectsCatastrophicBacktracking() {
        // Catastrophic nested quantifiers
        assertTrue(BlockManager.isDangerousRegexPattern("(a+)+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(.*)*"))
        assertTrue(BlockManager.isDangerousRegexPattern("([a-z]+)+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(a|b+)+"))
        assertTrue(BlockManager.isDangerousRegexPattern("a++"))

        // Safe linear patterns
        assertFalse(BlockManager.isDangerousRegexPattern(".*(广告|兼职|刷单).*"))
        assertFalse(BlockManager.isDangerousRegexPattern("^[0-9]{3,8}$"))
        assertFalse(BlockManager.isDangerousRegexPattern("hello\\s+world"))
        assertFalse(BlockManager.isDangerousRegexPattern(null))
        assertFalse(BlockManager.isDangerousRegexPattern(""))
    }

    @Test
    fun simulateCheck_defaultAllowsContentWhenNoRulesHit() {
        val res = BlockManager.simulateCheck(
            content = "大家好，这是一条正常测试发言",
            userId = 12345L,
            userName = "正常用户",
            userLevel = 8,
            userIp = "北京",
            forumName = "贴吧",
        )
        assertFalse(res.isBlocked)
        assertFalse(res.isWhitelisted)
        assertTrue(res.reason.contains("未命中"))
    }

    @Test
    fun filterResult_sealedInterfaceContract() {
        val allowed: BlockManager.FilterResult = BlockManager.FilterResult.Allowed
        assertTrue(allowed is BlockManager.FilterResult.Allowed)

        val blocked: BlockManager.FilterResult = BlockManager.FilterResult.Blocked(
            type = 0,
            reason = "关键词: 刷单",
            ruleId = 99L,
            matchedTarget = "刷单"
        )
        assertTrue(blocked is BlockManager.FilterResult.Blocked)
        assertEquals(99L, (blocked as BlockManager.FilterResult.Blocked).ruleId)
        assertEquals("关键词: 刷单", blocked.reason)
        assertEquals("刷单", blocked.matchedTarget)
    }

    @Test
    fun validateBlockRule_checksAllRuleTypesAndCategories() {
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = -1, type = Block.TYPE_KEYWORD, keywords = "[\"spam\"]")
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = 999)
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[]")
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[\" \"]")
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_KEYWORD, keywords = "[\"推广\"]")
            ) is BlockFilterUtil.RuleValidationResult.Valid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_WHITE_LIST, type = Block.TYPE_USER, username = " ", uid = "")
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_WHITE_LIST, type = Block.TYPE_USER, uid = "12345")
            ) is BlockFilterUtil.RuleValidationResult.Valid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_USER_LEVEL, minLevel = 0)
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_USER_LEVEL, minLevel = 19)
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_USER_LEVEL, minLevel = 5)
            ) is BlockFilterUtil.RuleValidationResult.Valid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_IP_REGION, ipRegion = " ")
            ) is BlockFilterUtil.RuleValidationResult.Invalid
        )
        assertTrue(
            BlockFilterUtil.validateBlockRule(
                Block(category = Block.CATEGORY_BLACK_LIST, type = Block.TYPE_IP_REGION, ipRegion = "北京")
            ) is BlockFilterUtil.RuleValidationResult.Valid
        )
    }

    @Test
    fun normalizeBlock_trimsFieldsAndConvertsBlanksToNull() {
        val raw = Block(
            category = Block.CATEGORY_BLACK_LIST,
            type = Block.TYPE_IP_REGION,
            username = "   ",
            uid = " 42 ",
            pattern = "  ^ad  ",
            ipRegion = "IP属地：上海 ",
            forum = "  ",
        )
        val normalized = BlockFilterUtil.normalizeBlock(raw)
        assertEquals(null, normalized.username)
        assertEquals("42", normalized.uid)
        assertEquals("^ad", normalized.pattern)
        assertEquals("上海", normalized.ipRegion)
        assertEquals(null, normalized.forum)
    }

    @Test
    fun importRulesFromJson_safeguardsAgainstInvalidInputs() {
        assertEquals(0, BlockManager.importRulesFromJson(""))
        assertEquals(0, BlockManager.importRulesFromJson("   "))
        assertEquals(0, BlockManager.importRulesFromJson("[]"))
        assertEquals(0, BlockManager.importRulesFromJson("not valid json"))
        val giantJson = "[" + "{}".repeat(300_000) + "]"
        assertEquals(0, BlockManager.importRulesFromJson(giantJson))
    }

    @Test
    fun isDangerousRegexPattern_detectsNestedParenthesesOverlappingAlternationAndWildcardBacktracking() {
        // Nested quantifier groups across multiple parentheses
        assertTrue(BlockManager.isDangerousRegexPattern("((a)+)+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(((a)+))+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(a+)*"))
        assertTrue(BlockManager.isDangerousRegexPattern("((a){2,})+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(a{1,5})+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(?i:(a+)+)"))
        assertTrue(BlockManager.isDangerousRegexPattern("a+?+"))

        // Overlapping alternations inside repeated groups
        assertTrue(BlockManager.isDangerousRegexPattern("(a|aa)+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(ab|a)+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(\\w|\\d)+"))
        assertTrue(BlockManager.isDangerousRegexPattern("([a-z]|[a-z0-9])+"))
        assertTrue(BlockManager.isDangerousRegexPattern("(.|a)+"))

        // Excessive unbounded wildcards (polynomial backtracking)
        assertTrue(BlockManager.isDangerousRegexPattern(".*.*.*.*"))
        assertTrue(BlockManager.isDangerousRegexPattern(".*a.*a.*a.*b"))
        assertTrue(BlockManager.isDangerousRegexPattern(".*.*"))

        // Normal user regexes must remain accepted
        assertFalse(BlockManager.isDangerousRegexPattern("^(广告|推广|兼职).*"))
        assertFalse(BlockManager.isDangerousRegexPattern(".*(广告|兼职|刷单).*"))
        assertFalse(BlockManager.isDangerousRegexPattern("https?://[a-z0-9.-]+/\\S+"))
        assertFalse(BlockManager.isDangerousRegexPattern("(\\d{2}-){2}"))
        assertFalse(BlockManager.isDangerousRegexPattern("(广告|兼职)+"))
        assertFalse(BlockManager.isDangerousRegexPattern("^(?=.*广告)(?=.*兼职).*$"))
        assertFalse(BlockManager.isDangerousRegexPattern("\\(\\+\\)+"))
        assertFalse(BlockManager.isDangerousRegexPattern("[+*]+"))
        assertFalse(BlockManager.isDangerousRegexPattern("a+?b+?"))
        assertFalse(BlockManager.isDangerousRegexPattern("a.*b|c.*d|e.*f"))
    }

    @Test
    fun validateBlockRuleAndNormalization_enforceSafetyAndTrimming() {
        assertTrue(BlockFilterUtil.validateRegexPattern("((a)+)+") is BlockFilterUtil.RuleValidationResult.Invalid)
        assertTrue(BlockFilterUtil.validateRegexPattern("[unclosed") is BlockFilterUtil.RuleValidationResult.Invalid)
        assertTrue(BlockFilterUtil.validateRegexPattern("   ") is BlockFilterUtil.RuleValidationResult.Invalid)
        assertTrue(BlockFilterUtil.validateRegexPattern("^(广告|推广).*") is BlockFilterUtil.RuleValidationResult.Valid)

        val raw = Block(
            category = Block.CATEGORY_BLACK_LIST,
            type = Block.TYPE_IP_REGION,
            ipRegion = " IP属地：广东 ",
            forum = "  显卡  ",
        )
        val (normalized, result) = BlockManager.validateAndNormalize(raw)
        assertTrue(result is BlockFilterUtil.RuleValidationResult.Valid)
        assertEquals("广东", normalized.ipRegion)
        assertEquals("显卡", normalized.forum)
    }
}
