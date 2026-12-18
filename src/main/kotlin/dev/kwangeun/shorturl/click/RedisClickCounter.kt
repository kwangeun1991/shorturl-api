package dev.kwangeun.shorturl.click

import org.springframework.data.redis.core.StringRedisTemplate

/**
 * 서버 여러 대가 같은 카운터를 쓰는 구현.
 *
 * - increment: INCR click:{code} 후 SADD dirty {code}. INCR 은 원자적이라 동시 클릭에도 값이 빠지지 않는다.
 * - drain: SPOP 으로 바뀐 코드를 꺼낸 뒤 GETDEL 로 값을 가져가며 지운다.
 *   SPOP 과 GETDEL 사이에 들어온 클릭은 GETDEL 값에 포함되고, GETDEL 뒤에 들어온 클릭은 키와 dirty 가
 *   다시 생겨 다음 주기에 반영된다. 어느 쪽이든 유실·중복이 없다.
 */
class RedisClickCounter(private val redis: StringRedisTemplate) : ClickCounter {

    override fun increment(code: String) {
        redis.opsForValue().increment(countKey(code))
        redis.opsForSet().add(DIRTY_KEY, code)
    }

    override fun drain(max: Int): Map<String, Long> {
        val codes = redis.opsForSet().pop(DIRTY_KEY, max.toLong()) ?: return emptyMap()
        val drained = mutableMapOf<String, Long>()
        for (code in codes) {
            val value = redis.opsForValue().getAndDelete(countKey(code))?.toLongOrNull() ?: continue
            if (value > 0) drained[code] = value
        }
        return drained
    }

    override fun restore(counts: Map<String, Long>) {
        counts.forEach { (code, delta) ->
            redis.opsForValue().increment(countKey(code), delta)
            redis.opsForSet().add(DIRTY_KEY, code)
        }
    }

    override fun pending(code: String): Long = redis.opsForValue().get(countKey(code))?.toLongOrNull() ?: 0

    private fun countKey(code: String) = "$KEY_PREFIX$code"

    companion object {
        private const val KEY_PREFIX = "shorturl:click:"
        private const val DIRTY_KEY = "shorturl:click:dirty"
    }
}
