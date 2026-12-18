package dev.kwangeun.shorturl.link

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant

@Entity
@Table(name = "short_url", uniqueConstraints = [UniqueConstraint(name = "uk_short_url_code", columnNames = ["code"])])
class ShortUrl(
    @Column(nullable = false, length = 10)
    val code: String,

    @Column(name = "original_url", nullable = false, length = 2000)
    val originalUrl: String,

    @Column(name = "expires_at", nullable = false)
    val expiresAt: Instant,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null

    /** 스케줄러가 Redis 에 모인 클릭 수를 주기적으로 더한다. 요청마다 이 컬럼을 UPDATE 하지 않는다. */
    @Column(name = "click_count", nullable = false)
    var clickCount: Long = 0

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()

    fun isExpired(now: Instant): Boolean = !now.isBefore(expiresAt)
}
