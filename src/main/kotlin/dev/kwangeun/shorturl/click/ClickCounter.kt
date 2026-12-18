package dev.kwangeun.shorturl.click

import java.util.concurrent.ConcurrentHashMap

/**
 * 클릭 수를 DB 에 바로 쓰지 않고 모아 두는 저장소.
 *
 * 인기 링크 하나에 클릭이 몰리면 같은 행을 UPDATE 하려는 요청이 줄을 서서(행 락 경합) 리다이렉트가 느려진다.
 * 클릭은 메모리·Redis 에서 더하기만 하고, [ClickFlusher] 가 주기적으로 한 번에 DB 에 반영한다.
 */
interface ClickCounter {

    fun increment(code: String)

    /** 반영 대기 중인 클릭 수를 최대 [max] 개 코드만큼 꺼내고 저장소에서 지운다. */
    fun drain(max: Int): Map<String, Long>

    /** DB 반영에 실패한 클릭 수를 되돌려 놓아, 다음 주기에 다시 반영되게 한다. */
    fun restore(counts: Map<String, Long>)

    fun pending(code: String): Long
}

/**
 * 서버 한 대(로컬·테스트)용. ConcurrentHashMap 의 merge/remove 는 키 단위로 원자적이라,
 * drain 도중 들어온 클릭은 새 항목으로 쌓여 다음 drain 때 반영된다(유실 없음).
 */
class InMemoryClickCounter : ClickCounter {

    private val counts = ConcurrentHashMap<String, Long>()

    override fun increment(code: String) {
        counts.merge(code, 1L, Long::plus)
    }

    override fun drain(max: Int): Map<String, Long> {
        val drained = mutableMapOf<String, Long>()
        for (code in counts.keys) {
            if (drained.size >= max) break
            counts.remove(code)?.let { drained[code] = it }
        }
        return drained
    }

    override fun restore(counts: Map<String, Long>) {
        counts.forEach { (code, delta) -> this.counts.merge(code, delta, Long::plus) }
    }

    override fun pending(code: String): Long = counts[code] ?: 0
}
