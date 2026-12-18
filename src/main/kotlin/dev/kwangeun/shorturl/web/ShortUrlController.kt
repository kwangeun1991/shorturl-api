package dev.kwangeun.shorturl.web

import dev.kwangeun.shorturl.link.CodeGenerator
import dev.kwangeun.shorturl.link.CreatedLink
import dev.kwangeun.shorturl.link.LinkExpiredException
import dev.kwangeun.shorturl.link.LinkNotFoundException
import dev.kwangeun.shorturl.link.LinkStats
import dev.kwangeun.shorturl.link.ShortUrlService
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import java.net.URI
import java.time.Duration
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
class ShortUrlController(private val service: ShortUrlService) {

    data class CreateRequest(
        @field:NotBlank val url: String,
        @field:Min(1) @field:Max(365) val expiresInDays: Long? = null,
    )

    /** 실제 서비스에서는 내부 시스템만 호출하도록 API 키·사내망 제한을 둔다. */
    @PostMapping("/api/short-urls")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@Valid @RequestBody request: CreateRequest): CreatedLink =
        service.create(request.url, request.expiresInDays?.let(Duration::ofDays))

    /** 코드 형식이 아니면(길이·문자) DB·캐시를 조회하지 않고 바로 404 로 끝낸다. 무작위 경로 대입 요청이 DB 까지 가지 않게 한다. */
    @GetMapping("/{code:[0-9A-Za-z]+}")
    fun redirect(@PathVariable code: String): ResponseEntity<Void> {
        if (!CodeGenerator.CODE_PATTERN.matches(code)) throw LinkNotFoundException()
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(service.resolve(code))).build()
    }

    @GetMapping("/api/short-urls/{code}/stats")
    fun stats(@PathVariable code: String): LinkStats = service.stats(code)

    @ExceptionHandler(LinkNotFoundException::class)
    fun notFound(e: LinkNotFoundException): ProblemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.message)

    @ExceptionHandler(LinkExpiredException::class)
    fun expired(e: LinkExpiredException): ProblemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.GONE, e.message)

    @ExceptionHandler(IllegalArgumentException::class)
    fun badRequest(e: IllegalArgumentException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.message)
}
