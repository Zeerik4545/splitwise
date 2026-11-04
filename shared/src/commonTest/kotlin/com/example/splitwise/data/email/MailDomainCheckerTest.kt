package com.example.splitwise.data.email

import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.Test

class MailDomainCheckerTest {

    @Test
    fun mxAnswer_isOk() {
        val json = """{"Status":0,"TC":false,"Question":[{"name":"company.pk.","type":15}],
            "Answer":[{"name":"company.pk.","type":5,"TTL":300,"data":"mail.company.pk."},
                      {"name":"mail.company.pk.","type":15,"TTL":300,"data":"10 mx.company.pk."}]}"""
        assertEquals(MailDomainStatus.OK, parseMxResponse(json))
    }

    @Test
    fun nxdomain_isNoDomain() {
        val json = """{"Status":3,"Question":[{"name":"nope-xyz.com.","type":15}],
            "Authority":[{"name":"com.","type":6,"TTL":900,"data":"a.gtld-servers.net. nstld.verisign-grs.com. 1 1800 900 604800 86400"}]}"""
        assertEquals(MailDomainStatus.NO_DOMAIN, parseMxResponse(json))
    }

    @Test
    fun noMxAnswer_orNullMx_isNoMail() {
        assertEquals(MailDomainStatus.NO_MAIL, parseMxResponse("""{"Status":0,"Question":[{"name":"site.com.","type":15}]}"""))
        assertEquals(MailDomainStatus.NO_MAIL, parseMxResponse("""{"Status":0,"Answer":[{"name":"site.com.","type":15,"data":"0 ."}]}"""))
    }

    @Test
    fun serverFailure_isUnknown() {
        assertEquals(MailDomainStatus.UNKNOWN, parseMxResponse("""{"Status":2}"""))
    }

    @Test
    fun popularProviders_skipTheNetwork() = runTest {
        assertEquals(MailDomainStatus.OK, MailDomainChecker.check("gmail.com"))
    }

    @Test
    fun formEncode_isUrlEncoderUtf8() {
        assertEquals("company.pk", formEncode("company.pk"))
        assertEquals("a+b%2B%C3%A9.-*_%7E%2F", formEncode("a b+é.-*_~/"))
    }
}
