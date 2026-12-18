package dev.kwangeun.shorturl.config

import java.time.Clock
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ClockConfig {

    /** 만료 판정을 테스트에서 시간을 옮겨 가며 확인할 수 있도록 빈으로 둔다. */
    @Bean
    fun clock(): Clock = Clock.systemUTC()
}
