package com.yplay.player.twins

/**
 * Pure-Kotlin disposable / throwaway email blocker shared by sign-up & OTP flows
 * to save SMTP quota and block low-effort bots before hitting Supabase Auth.
 */
object DisposableEmailBlocker {
    private val BLOCKED_DOMAINS = setOf(
        "mailinator.com",
        "tempmail.com",
        "temp-mail.org",
        "temp-mail.io",
        "10minutemail.com",
        "10minutemail.net",
        "guerrillamail.com",
        "guerrillamail.net",
        "guerrillamail.org",
        "guerrillamail.biz",
        "sharklasers.com",
        "yopmail.com",
        "yopmail.fr",
        "throwaway.email",
        "getnada.com",
        "dispostable.com",
        "maildrop.cc",
        "trashmail.com",
        "fakeinbox.com",
        "mohmal.com",
        "emailondeck.com",
        "mailnesia.com",
        "mintemail.com",
        "tempail.com",
        "tmpmail.org",
        "tmpmail.net"
    )

    fun extractDomain(email: String): String =
        email.trim().lowercase().substringAfterLast('@', "").trimEnd('.')

    fun isDisposable(email: String): Boolean {
        val domain = extractDomain(email)
        if (domain.isBlank() || '.' !in domain) return false
        if (domain in BLOCKED_DOMAINS) return true
        return BLOCKED_DOMAINS.any { blocked -> domain.endsWith(".$blocked") }
    }
}
