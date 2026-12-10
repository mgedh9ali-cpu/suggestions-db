package com.example.automation
import org.junit.Assert.assertEquals
import org.junit.Test
class OtpPrivacyTest {
    @Test fun description() = assertEquals("6-digit code", OtpPrivacy.describe("123456"))
}
