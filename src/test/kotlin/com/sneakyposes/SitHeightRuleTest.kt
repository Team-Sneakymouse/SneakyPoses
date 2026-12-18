package com.sneakyposes

import com.sneakyposes.util.SitHeightRule
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SitHeightRuleTest {
    @Test fun onGround() = assertTrue(SitHeightRule.allowed(0.0))
    @Test fun fiveBlocksAllowed() = assertTrue(SitHeightRule.allowed(5.0))
    @Test fun sixBlocksRefused() = assertFalse(SitHeightRule.allowed(6.0))
    @Test fun voidRefused() = assertFalse(SitHeightRule.allowed(null))
}
