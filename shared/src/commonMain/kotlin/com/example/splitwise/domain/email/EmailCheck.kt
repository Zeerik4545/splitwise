package com.example.splitwise.domain.email

/** Why an email looks wrong. Only ever a warning: the user can still add the address. */
sealed interface EmailIssue {
    /** [suggestion] is the full corrected address. */
    data class Typo(val suggestion: String) : EmailIssue
    data object TestAddress : EmailIssue
    data object Disposable : EmailIssue
    /** From the online check: the domain doesn't exist. */
    data object NoDomain : EmailIssue
    /** From the online check: the domain has no mail servers. */
    data object NoMailServer : EmailIssue
}

/** Where most invites go: typo targets, and never looked up online. */
internal val PopularMailDomains = setOf(
    "gmail.com", "googlemail.com", "yahoo.com", "hotmail.com", "outlook.com", "live.com", "icloud.com", "me.com",
    "proton.me", "protonmail.com", "aol.com", "msn.com", "yandex.com", "gmx.com", "zoho.com",
)

// Real domains one letter from a popular one (gmail -> mail/ymail, icloud -> cloud).
private val RealLookalikes = setOf("mail.com", "ymail.com", "cloud.com")

private val TestDomains = setOf("example.com", "example.org", "example.net", "test.com", "domain.com", "email.com")
private val ReservedTlds = setOf("test", "example", "invalid", "localhost")
private val PlaceholderLocals = setOf(
    "test", "testing", "tester", "demo", "dummy", "fake", "sample", "example", "asdf", "qwerty",
    "abc", "abcd", "xyz", "user", "noreply", "no-reply",
)

// ponytail: a hand-picked list of the biggest throwaway services; a maintained list if they slip through.
private val DisposableDomains = setOf(
    "mailinator.com", "10minutemail.com", "10minutemail.net", "20minutemail.com", "guerrillamail.com",
    "guerrillamail.net", "guerrillamail.org", "guerrillamail.biz", "guerrillamail.de", "guerrillamailblock.com",
    "sharklasers.com", "grr.la", "pokemail.net", "spam4.me", "temp-mail.org", "temp-mail.io", "tempmail.net",
    "tempmailo.com", "tempail.com", "tempr.email", "tempinbox.com", "throwawaymail.com", "yopmail.com",
    "yopmail.net", "yopmail.fr", "trashmail.com", "trashmail.de", "trashmail.net", "getnada.com", "nada.email",
    "dispostable.com", "maildrop.cc", "mailnesia.com", "mintemail.com", "mohmal.com", "mailcatch.com",
    "fakeinbox.com", "emailondeck.com", "spamgourmet.com", "mytemp.email", "discard.email", "discardmail.com",
    "burnermail.io", "moakt.com", "mailsac.com", "harakirimail.com", "jetable.org", "mail.tm", "1secmail.com",
    "1secmail.net", "1secmail.org", "emailfake.com", "dropmail.me", "getairmail.com", "anonbox.net",
    "spambox.us", "mailpoof.com", "inboxkitten.com", "tmpmail.org",
)

/**
 * The first reason [email] looks like a test, throwaway or mistyped address, or null. Offline and
 * conservative: placeholder words only count as the whole local part, so abc.khan@gmail.com passes.
 * Expects a normalised address (trimmed, lowercase) that already passed the format check.
 */
fun checkEmail(email: String): EmailIssue? {
    val local = email.substringBeforeLast('@')
    val domain = email.substringAfterLast('@')
    return when {
        isTestAddress(local, domain) -> EmailIssue.TestAddress
        DisposableDomains.any { domain == it || domain.endsWith(".$it") } -> EmailIssue.Disposable
        else -> popularDomainFor(domain)?.let { EmailIssue.Typo("$local@$it") }
    }
}

private fun isTestAddress(local: String, domain: String): Boolean =
    domain in TestDomains ||
        domain.substringAfterLast('.') in ReservedTlds ||
        local.trimEnd(Char::isDigit) in PlaceholderLocals || // test, test1, user123
        local == domain.substringBefore('.') || // hh@hh.com
        (local.length > 1 && local.all { it == local[0] }) || // aaa, 1111
        (local.length >= 3 && "1234567890".startsWith(local))

/** The popular provider [domain] is probably a slip of, or null. */
private fun popularDomainFor(domain: String): String? {
    if (domain in PopularMailDomains || domain in RealLookalikes) return null
    val name = domain.substringBefore('.')
    val tld = domain.substringAfter('.')
    return PopularMailDomains
        .filter { popular ->
            val popularName = popular.substringBefore('.')
            // Short names sit one letter from real domains (aol/aon, gmx/gm, live/line): only fix their TLD.
            val slack = when {
                popularName.length >= 7 -> 2
                popularName.length >= 5 -> 1
                else -> 0
            }
            // TLD within one edit catches .co/.cm/.con but not real regional ones (.ca, .co.uk, .de).
            editDistance(name, popularName) <= slack && editDistance(tld, popular.substringAfter('.')) <= 1
        }
        .minByOrNull { editDistance(domain, it) }
}

/** Edit distance where swapping two neighbours counts as one edit (gmial -> gmail). */
private fun editDistance(a: String, b: String): Int {
    val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
    for (i in 1..a.length) for (j in 1..b.length) {
        d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
    }
    return d[a.length][b.length]
}
