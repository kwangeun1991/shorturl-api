package dev.kwangeun.shorturl

import dev.kwangeun.shorturl.click.ClickCounter
import dev.kwangeun.shorturl.click.ClickFlusher
import dev.kwangeun.shorturl.link.ShortUrlRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper

/** 스케줄러 대신 테스트에서 flush() 를 직접 호출해 반영 시점을 제어한다. */
@SpringBootTest(properties = ["app.short-url.flush-interval=1h", "spring.cache.type=none"])
@AutoConfigureMockMvc
class ShortUrlApiTest @Autowired constructor(
    private val mockMvc: MockMvc,
    private val repository: ShortUrlRepository,
    private val flusher: ClickFlusher,
    private val clickCounter: ClickCounter,
    private val clock: MutableClock,
) {

    /** 만료를 확인하려고 시간을 앞으로 돌릴 수 있는 Clock */
    class MutableClock(var instant: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = instant
    }

    @TestConfiguration
    class TestConfig {
        @Bean
        @Primary
        fun mutableClock() = MutableClock(Instant.parse("2026-12-01T00:00:00Z"))
    }

    private val jsonMapper = JsonMapper.builder().build()

    @BeforeEach
    fun setUp() {
        clickCounter.drain(Int.MAX_VALUE)
        repository.deleteAll()
        clock.instant = Instant.parse("2026-12-01T00:00:00Z")
    }

    private fun create(url: String, days: Int? = null): String {
        val body = mockMvc.post("/api/short-urls") {
            contentType = MediaType.APPLICATION_JSON
            content = if (days == null) """{"url":"$url"}""" else """{"url":"$url","expiresInDays":$days}"""
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return jsonMapper.readTree(body).get("code").asString()
    }

    @Test
    @DisplayName("단축 URL 로 접속하면 원본으로 302 리다이렉트하고, 클릭 수는 flush 후 DB 에 반영된다")
    fun redirectAndCountClicks() {
        val code = create("https://example.com/event?id=10")

        repeat(5) {
            mockMvc.get("/$code").andExpect {
                status { isFound() }
                header { string("Location", "https://example.com/event?id=10") }
            }
        }
        // 아직 DB 에는 0, 통계 API 는 대기 중인 클릭까지 더해서 보여 준다.
        assertEquals(0, repository.findByCode(code)!!.clickCount)
        mockMvc.get("/api/short-urls/$code/stats").andExpect { jsonPath("$.clickCount") { value(5) } }

        assertEquals(5, flusher.flush())
        assertEquals(5, repository.findByCode(code)!!.clickCount)
        mockMvc.get("/api/short-urls/$code/stats").andExpect { jsonPath("$.clickCount") { value(5) } }
    }

    @Test
    @DisplayName("만료된 링크는 410, 없는 코드·코드 형식이 아닌 경로는 404")
    fun expiredAndUnknown() {
        val code = create("https://example.com/a", days = 1)
        clock.instant = clock.instant.plus(Duration.ofDays(1))

        mockMvc.get("/$code").andExpect { status { isGone() } }
        mockMvc.get("/ZZZZZZZ").andExpect { status { isNotFound() } }
        mockMvc.get("/abc").andExpect { status { isNotFound() } }
    }

    @Test
    @DisplayName("허용하지 않은 도메인은 단축하지 않는다")
    fun rejectsForeignDomain() {
        mockMvc.post("/api/short-urls") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"url":"https://example.com@evil.com/login"}"""
        }.andExpect { status { isBadRequest() } }
    }
}
