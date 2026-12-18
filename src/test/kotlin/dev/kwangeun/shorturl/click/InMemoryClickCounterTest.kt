package dev.kwangeun.shorturl.click

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class InMemoryClickCounterTest {

    @Test
    @DisplayName("클릭이 들어오는 도중에 계속 drain 해도 클릭 수가 빠지거나 두 번 세지지 않는다")
    fun noLossWhileDraining() {
        val counter = InMemoryClickCounter()
        val threads = 8
        val clicksPerThread = 20_000
        val drainedTotal = AtomicLong()
        val draining = AtomicBoolean(true)
        val start = CountDownLatch(1)

        val drainer = thread {
            start.await()
            while (draining.get()) drainedTotal.addAndGet(counter.drain(10).values.sum())
        }
        val workers = Executors.newFixedThreadPool(threads)
        repeat(threads) { worker ->
            workers.submit {
                start.await()
                repeat(clicksPerThread) { counter.increment(if (it % 2 == 0) "AAAAAAA" else "BBBBBB$worker") }
            }
        }

        start.countDown()
        workers.shutdown()
        assertTrue(workers.awaitTermination(30, TimeUnit.SECONDS))
        draining.set(false)
        drainer.join()
        drainedTotal.addAndGet(counter.drain(Int.MAX_VALUE).values.sum())

        assertEquals((threads * clicksPerThread).toLong(), drainedTotal.get())
    }

    @Test
    @DisplayName("DB 반영에 실패해 되돌린 클릭은 다음 drain 에 합쳐서 나온다")
    fun restoreAddsBack() {
        val counter = InMemoryClickCounter()
        repeat(3) { counter.increment("AAAAAAA") }

        val drained = counter.drain(100)
        counter.increment("AAAAAAA")
        counter.restore(drained)

        assertEquals(4, counter.pending("AAAAAAA"))
        assertEquals(mapOf("AAAAAAA" to 4L), counter.drain(100))
        assertEquals(0, counter.pending("AAAAAAA"))
    }
}
