package dev.kwangeun.shorturl

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.cache.annotation.EnableCaching
import org.springframework.scheduling.annotation.EnableScheduling

@EnableCaching
@EnableScheduling
@ConfigurationPropertiesScan
@SpringBootApplication
class ShortUrlApplication

fun main(args: Array<String>) {
    runApplication<ShortUrlApplication>(*args)
}
