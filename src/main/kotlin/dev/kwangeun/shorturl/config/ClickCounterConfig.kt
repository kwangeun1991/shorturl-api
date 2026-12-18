package dev.kwangeun.shorturl.config

import dev.kwangeun.shorturl.click.ClickCounter
import dev.kwangeun.shorturl.click.InMemoryClickCounter
import dev.kwangeun.shorturl.click.RedisClickCounter
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.core.StringRedisTemplate

@Configuration
class ClickCounterConfig {

    @Bean
    fun clickCounter(properties: ShortUrlProperties, redisTemplate: ObjectProvider<StringRedisTemplate>): ClickCounter =
        when (properties.clickCounter) {
            "redis" -> RedisClickCounter(redisTemplate.getObject())
            "memory" -> InMemoryClickCounter()
            else -> throw IllegalStateException("지원하지 않는 click-counter 설정입니다: ${properties.clickCounter}")
        }
}
