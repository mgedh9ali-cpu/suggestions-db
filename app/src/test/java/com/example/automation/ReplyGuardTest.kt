package com.example.automation

import org.junit.Assert.*
import org.junit.Test

class ReplyGuardTest {
    @Test fun wildcardAndBlankDenied() {
        assertFalse(ReplyGuard.isAllowed("*", "com.example.chat"))
        assertFalse(ReplyGuard.isAllowed("", "com.example.chat"))
    }
    @Test fun exactPackageRequired() {
        assertTrue(ReplyGuard.isAllowed("com.example.chat", "com.example.chat"))
        assertFalse(ReplyGuard.isAllowed("com.example.chat", "com.other.chat"))
    }
}
