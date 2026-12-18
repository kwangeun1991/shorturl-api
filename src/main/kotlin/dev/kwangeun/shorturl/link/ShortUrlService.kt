package dev.kwangeun.shorturl.link

import dev.kwangeun.shorturl.click.ClickCounter
import dev.kwangeun.shorturl.config.ShortUrlProperties
import java.io.Serializable
import java.time.Clock
import java.time.Duration
import java.time.Instant
import org.springframework.cache.annotation.Cacheable
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service

class LinkNotFoundException : RuntimeException("단축 URL 이 없습니다.")
class LinkExpiredException : RuntimeException("만료된 단축 URL 입니다.")

data class CreatedLink(val code: String, val shortUrl: String, val expiresAt: Instant)
data class LinkStats(val code: String, val originalUrl: String, val clickCount: Long, val expiresAt: Instant)

/** 리다이렉트 경로에서 캐시에 담는 최소 정보 */
data class LinkTarget(val originalUrl: String, val expiresAt: Instant) : Serializable

@Service
class ShortUrlService(
    private val repository: ShortUrlRepository,
    private val codeGenerator: CodeGenerator,
    private val urlPolicy: UrlPolicy,
    private val clickCounter: ClickCounter,
    private val targetLookup: LinkTargetLookup,
    private val properties: ShortUrlProperties,
    private val clock: Clock,
) {

    fun create(url: String, ttl: Duration?): CreatedLink {
        val normalized = urlPolicy.validate(url)
        val expiresAt = Instant.now(clock).plus(ttl ?: properties.defaultTtl)

        // 코드 충돌 확률은 매우 낮지만 0 은 아니다. 유일 키 위반이면 새 코드로 다시 시도한다.
        repeat(MAX_CODE_ATTEMPTS) {
            val code = codeGenerator.next()
            try {
                repository.saveAndFlush(ShortUrl(code, normalized, expiresAt))
                return CreatedLink(code, "${properties.baseUrl}/$code", expiresAt)
            } catch (e: DataIntegrityViolationException) {
                if (!repository.existsByCode(code)) throw e
            }
        }
        throw IllegalStateException("단축 코드를 만들지 못했습니다.")
    }

    /** 리다이렉트: 원본 주소를 캐시에서 찾고 클릭 수는 카운터에만 더한다. DB 쓰기가 없다. */
    fun resolve(code: String): String {
        val target = targetLookup.find(code) ?: throw LinkNotFoundException()
        if (!Instant.now(clock).isBefore(target.expiresAt)) throw LinkExpiredException()
        clickCounter.increment(code)
        return target.originalUrl
    }

    /** DB 에 반영된 값 + 아직 반영 대기 중인 값 */
    fun stats(code: String): LinkStats {
        val link = repository.findByCode(code) ?: throw LinkNotFoundException()
        return LinkStats(code, link.originalUrl, link.clickCount + clickCounter.pending(code), link.expiresAt)
    }

    companion object {
        private const val MAX_CODE_ATTEMPTS = 5
    }
}

/** 캐시 프록시가 동작하도록 별도 빈으로 둔다 (같은 클래스 안 호출은 @Cacheable 을 거치지 않는다). */
@Service
class LinkTargetLookup(private val repository: ShortUrlRepository) {

    /** 단축 URL 은 만든 뒤 바뀌지 않으므로 캐시해도 무효화할 일이 없다. 없는 코드(null)는 캐시하지 않는다. */
    @Cacheable(cacheNames = ["linkTarget"], key = "#code", unless = "#result == null")
    fun find(code: String): LinkTarget? = repository.findByCode(code)?.let { LinkTarget(it.originalUrl, it.expiresAt) }
}
