package id.biz.mitraabadi.trader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskPolicyTest {
    @Test fun fivePositionsAreAllowedButSixAreNot() {
        assertTrue(RiskPolicy.canOpenMore(4, 5))
        assertFalse(RiskPolicy.canOpenMore(5, 5))
        assertFalse(RiskPolicy.canOpenMore(0, 6))
    }

    @Test fun riskLimitsStayWithinConfiguredSafetyBounds() {
        assertNull(RiskPolicy.validate(0.25, 1.0, 10.0, 5, 120))
        assertNotNull(RiskPolicy.validate(0.60, 1.0, 10.0, 5, 120))
        assertNotNull(RiskPolicy.validate(0.25, 1.2, 10.0, 5, 120))
        assertNotNull(RiskPolicy.validate(0.25, 1.0, 10.0, 6, 120))
    }
}
