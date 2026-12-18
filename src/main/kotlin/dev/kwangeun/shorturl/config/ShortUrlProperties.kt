package dev.kwangeun.shorturl.config

import java.time.Duration
import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * @param baseUrl 단축 URL 앞부분 (예: https://go.example.com)
 * @param allowedHosts 단축할 수 있는 대상 도메인. ".example.com" 처럼 점으로 시작하면 하위 도메인까지 허용한다.
 * @param clickCounter 클릭 수 임시 저장소: redis(서버 여러 대) | memory(단일 서버·로컬)
 * @param flushBatchSize 한 번에 DB 로 옮기는 단축 URL 수
 */
@ConfigurationProperties(prefix = "app.short-url")
data class ShortUrlProperties(
    val baseUrl: String = "http://localhost:8084",
    val allowedHosts: List<String> = emptyList(),
    val defaultTtl: Duration = Duration.ofDays(90),
    val clickCounter: String = "memory",
    val flushBatchSize: Int = 1000,
)
