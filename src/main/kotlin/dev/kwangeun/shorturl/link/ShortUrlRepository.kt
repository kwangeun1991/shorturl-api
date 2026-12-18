package dev.kwangeun.shorturl.link

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query

interface ShortUrlRepository : JpaRepository<ShortUrl, Long> {

    fun findByCode(code: String): ShortUrl?

    fun existsByCode(code: String): Boolean

    /** 읽고-더하고-쓰기 대신 DB 에서 원자적으로 더해, 서버 여러 대가 동시에 반영해도 값이 덮어써지지 않게 한다. */
    @Modifying
    @Query("update ShortUrl s set s.clickCount = s.clickCount + :delta where s.code = :code")
    fun addClicks(code: String, delta: Long): Int
}
