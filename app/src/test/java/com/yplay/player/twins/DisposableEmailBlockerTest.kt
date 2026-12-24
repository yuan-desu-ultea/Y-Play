package com.yplay.player.twins

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisposableEmailBlockerTest {
    @Test
    fun blocksCommonDisposableDomainsAndSubdomains() {
        assertTrue(DisposableEmailBlocker.isDisposable("bot@mailinator.com"))
        assertTrue(DisposableEmailBlocker.isDisposable("  TEST@SUB.YOPMAIL.COM  "))
        assertTrue(DisposableEmailBlocker.isDisposable("x@10minutemail.com"))
        assertTrue(DisposableEmailBlocker.isDisposable("a@temp-mail.org"))
    }

    @Test
    fun allowsStandardEmailProviders() {
        assertFalse(DisposableEmailBlocker.isDisposable("alex@gmail.com"))
        assertFalse(DisposableEmailBlocker.isDisposable("maya@outlook.com"))
        assertFalse(DisposableEmailBlocker.isDisposable("rohan@proton.me"))
        assertFalse(DisposableEmailBlocker.isDisposable("not-an-email"))
    }
}
