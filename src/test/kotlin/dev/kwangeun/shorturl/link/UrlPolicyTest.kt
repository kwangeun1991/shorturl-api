package dev.kwangeun.shorturl.link

import dev.kwangeun.shorturl.config.ShortUrlProperties
import kotlin.test.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class UrlPolicyTest {

    private val policy = UrlPolicy(ShortUrlProperties(allowedHosts = listOf("example.com", ".example.org")))

    @Test
    @DisplayName("허용 도메인과 하위 도메인(점으로 시작하는 설정)은 통과한다")
    fun allowsConfiguredHosts() {
        assertEquals("https://example.com/event?id=1", policy.validate("https://example.com/event?id=1"))
        assertEquals("https://m.example.org/a", policy.validate(" https://m.example.org/a "))
        assertEquals("http://example.org", policy.validate("http://example.org"))
    }

    @Test
    @DisplayName("허용하지 않은 도메인, 하위 도메인 비허용 설정, 비슷한 이름의 도메인은 막는다")
    fun rejectsOtherHosts() {
        assertThrows<IllegalArgumentException> { policy.validate("https://evil.com") }
        assertThrows<IllegalArgumentException> { policy.validate("https://m.example.com") }
        assertThrows<IllegalArgumentException> { policy.validate("https://notexample.org") }
    }

    @Test
    @DisplayName("계정 정보로 실제 접속지를 숨긴 URL, http(s) 가 아닌 스킴은 막는다")
    fun rejectsDisguisedUrls() {
        assertThrows<IllegalArgumentException> { policy.validate("https://example.com@evil.com/login") }
        assertThrows<IllegalArgumentException> { policy.validate("javascript:alert(1)") }
        assertThrows<IllegalArgumentException> { policy.validate("ftp://example.com/file") }
        assertThrows<IllegalArgumentException> { policy.validate("https://example.com/" + "a".repeat(2000)) }
    }
}
