package dev.kwangeun.shorturl.click

import dev.kwangeun.shorturl.config.ShortUrlProperties
import dev.kwangeun.shorturl.link.ShortUrlRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * 모아 둔 클릭 수를 주기적으로 DB 에 더한다. 링크당 UPDATE 는 주기마다 최대 한 번이다.
 */
@Component
class ClickFlusher(
    private val clickCounter: ClickCounter,
    private val repository: ShortUrlRepository,
    private val properties: ShortUrlProperties,
    transactionManager: PlatformTransactionManager,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val transactionTemplate = TransactionTemplate(transactionManager)

    @Scheduled(fixedDelayString = "\${app.short-url.flush-interval:10s}")
    fun scheduledFlush() {
        try {
            flush()
        } catch (e: RuntimeException) {
            // 실패한 묶음은 flush 안에서 카운터로 되돌렸으므로 다음 주기에 다시 시도한다.
            log.error("클릭 수 DB 반영 실패, 다음 주기에 재시도합니다.", e)
        }
    }

    /** @return DB 에 반영한 클릭 수 합계 */
    fun flush(): Long {
        var total = 0L
        while (true) {
            val drained = clickCounter.drain(properties.flushBatchSize)
            if (drained.isEmpty()) break
            try {
                transactionTemplate.executeWithoutResult {
                    drained.forEach { (code, delta) -> repository.addClicks(code, delta) }
                }
            } catch (e: RuntimeException) {
                // 꺼낸 클릭을 버리면 그대로 유실되므로 되돌려 놓는다.
                clickCounter.restore(drained)
                throw e
            }
            total += drained.values.sum()
            if (drained.size < properties.flushBatchSize) break
        }
        return total
    }
}
