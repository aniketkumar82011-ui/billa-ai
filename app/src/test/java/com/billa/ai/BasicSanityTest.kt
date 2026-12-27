package com.billa.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class BasicSanityTest {
    @Test
    fun appVersionIsV1() {
        assertTrue(BuildConfig.VERSION_NAME.startsWith("1.0"))
        assertTrue(BuildConfig.BACKEND_BASE_URL.startsWith("https://"))
    }
}
