package dev.kwangeun.shorturl.link

import dev.kwangeun.shorturl.config.ShortUrlProperties
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale
import org.springframework.stereotype.Component

/**
 * 단축 대상 URL 검증. 아무 주소나 단축해 주면 회사 도메인을 앞세운 피싱·악성 링크 유포에 쓰인다.
 */
@Component
class UrlPolicy(properties: ShortUrlProperties) {

    private val allowedHosts = properties.allowedHosts.map { it.lowercase(Locale.ROOT) }

    /** @return 정규화한 URL. 허용하지 않는 URL 이면 IllegalArgumentException */
    fun validate(rawUrl: String): String {
        require(rawUrl.length <= MAX_LENGTH) { "URL 이 너무 깁니다." }
        val uri = try {
            URI(rawUrl.trim())
        } catch (e: URISyntaxException) {
            throw IllegalArgumentException("URL 형식이 아닙니다.")
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        require(scheme == "http" || scheme == "https") { "http, https 주소만 단축할 수 있습니다." }
        // "https://allowed.com@evil.com" 은 사람 눈에는 allowed.com 처럼 보이지만 실제 접속지는 evil.com 이다.
        require(uri.rawUserInfo == null) { "계정 정보가 포함된 URL 은 단축할 수 없습니다." }
        val host = uri.host?.lowercase(Locale.ROOT) ?: throw IllegalArgumentException("호스트가 없습니다.")
        require(isAllowed(host)) { "허용되지 않은 도메인입니다: $host" }
        return uri.toString()
    }

    private fun isAllowed(host: String): Boolean = allowedHosts.any { allowed ->
        if (allowed.startsWith(".")) host == allowed.substring(1) || host.endsWith(allowed) else host == allowed
    }

    companion object {
        const val MAX_LENGTH = 2000
    }
}
