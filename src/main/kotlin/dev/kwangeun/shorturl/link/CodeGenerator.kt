package dev.kwangeun.shorturl.link

import java.security.SecureRandom
import org.springframework.stereotype.Component

/**
 * 7자리 Base62 무작위 코드 (62^7 ≈ 3.5조 개).
 *
 * DB id 를 Base62 로 바꾸는 방식은 짧고 충돌이 없지만, 번호를 하나씩 올려 보면 남의 링크를 모두 훑을 수 있다.
 * 개인별 링크(성적표·결제 안내 등)에 쓰일 수 있어 추측할 수 없는 무작위 코드를 쓰고, 충돌은 유일 키로 막는다.
 */
@Component
class CodeGenerator {
    private val random = SecureRandom()

    fun next(): String = buildString(LENGTH) {
        repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
    }

    companion object {
        const val LENGTH = 7
        const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
        val CODE_PATTERN = Regex("^[0-9A-Za-z]{$LENGTH}$")
    }
}
