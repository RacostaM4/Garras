package com.noctuasilens.claves.domain

import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import kotlin.math.log2

enum class PasswordStrengthLevel {
    EMPTY,
    WEAK,
    FAIR,
    STRONG,
    EXCELLENT
}

enum class PasswordIssueKind {
    EMPTY,
    SHORT,
    WEAK_PATTERN,
    REUSED
}

data class PasswordStrengthResult(
    val entropyBits: Double,
    val level: PasswordStrengthLevel,
    val hasCommonPattern: Boolean
)

data class VaultHealthIssue(
    val entryId: String,
    val title: String,
    val kind: PasswordIssueKind,
    val entropyBits: Double
)

data class VaultHealthReport(
    val score: Int,
    val totalLogins: Int,
    val weakCount: Int,
    val reusedCount: Int,
    val emptyCount: Int,
    val strongCount: Int,
    val issues: List<VaultHealthIssue>
)

/**
 * Pure JVM offline password entropy estimator and vault hygiene analyzer.
 * Zero network calls, zero breach-API uploads.
 */
object PasswordHealthAnalyzer {

    private val COMMON_PASSWORDS = setOf(
        "password", "password1", "password123", "123456", "12345678", "123456789",
        "1234567890", "qwerty", "qwerty123", "abc123", "letmein", "welcome",
        "admin", "admin123", "iloveyou", "monkey", "dragon", "master",
        "contrasena", "contraseña", "clave", "clave123", "mexico123", "seguridad",
        "000000", "111111", "pass1234", "default", "changeme", "football"
    )

    private val KEYBOARD_SEQUENCES = listOf(
        "qwerty", "asdfgh", "zxcvbn", "123456", "234567", "345678",
        "456789", "abcdef", "987654", "654321", "098765"
    )

    fun evaluate(password: String): PasswordStrengthResult {
        if (password.isEmpty()) {
            return PasswordStrengthResult(
                entropyBits = 0.0,
                level = PasswordStrengthLevel.EMPTY,
                hasCommonPattern = false
            )
        }

        val poolSize = calculatePoolSize(password)
        val rawEntropy = if (poolSize > 1) {
            password.length * log2(poolSize.toDouble())
        } else {
            0.0
        }

        val lowered = password.lowercase()
        val isCommon = lowered in COMMON_PASSWORDS
        val hasSeq = KEYBOARD_SEQUENCES.any { seq -> lowered.contains(seq) }
        val hasRepeatRun = hasRepeatedCharacters(password, minRun = 4)
        val hasPattern = isCommon || hasSeq || hasRepeatRun

        var adjusted = rawEntropy
        if (isCommon) adjusted = adjusted.coerceAtMost(18.0)
        if (hasSeq) adjusted *= 0.65
        if (hasRepeatRun) adjusted *= 0.70

        // Bonus reduction if unique character ratio is very low.
        val uniqueRatio = password.toSet().size.toDouble() / password.length.toDouble()
        if (uniqueRatio < 0.45) {
            adjusted *= 0.75
        }

        val level = when {
            adjusted < 32.0 || password.length < 8 -> PasswordStrengthLevel.WEAK
            adjusted < 52.0 -> PasswordStrengthLevel.FAIR
            adjusted < 75.0 -> PasswordStrengthLevel.STRONG
            else -> PasswordStrengthLevel.EXCELLENT
        }

        return PasswordStrengthResult(
            entropyBits = adjusted.coerceAtLeast(0.0),
            level = level,
            hasCommonPattern = hasPattern
        )
    }

    fun analyzeVault(entries: List<VaultEntry>): VaultHealthReport {
        val logins = entries.filter { it.type == VaultEntryType.LOGIN }
        if (logins.isEmpty()) {
            return VaultHealthReport(
                score = 100,
                totalLogins = 0,
                weakCount = 0,
                reusedCount = 0,
                emptyCount = 0,
                strongCount = 0,
                issues = emptyList()
            )
        }

        val usageCounts = logins
            .filter { it.password.isNotEmpty() }
            .groupingBy { it.password }
            .eachCount()

        val issues = mutableListOf<VaultHealthIssue>()
        var emptyCount = 0
        var weakCount = 0
        var reusedCount = 0
        var strongCount = 0

        for (entry in logins) {
            val pwd = entry.password
            if (pwd.isEmpty()) {
                emptyCount++
                issues += VaultHealthIssue(
                    entryId = entry.id,
                    title = entry.title,
                    kind = PasswordIssueKind.EMPTY,
                    entropyBits = 0.0
                )
                continue
            }

            val eval = evaluate(pwd)
            val isReused = (usageCounts[pwd] ?: 0) > 1
            if (isReused) {
                reusedCount++
                issues += VaultHealthIssue(
                    entryId = entry.id,
                    title = entry.title,
                    kind = PasswordIssueKind.REUSED,
                    entropyBits = eval.entropyBits
                )
            }

            when {
                eval.hasCommonPattern && eval.level == PasswordStrengthLevel.WEAK -> {
                    weakCount++
                    issues += VaultHealthIssue(
                        entryId = entry.id,
                        title = entry.title,
                        kind = PasswordIssueKind.WEAK_PATTERN,
                        entropyBits = eval.entropyBits
                    )
                }
                pwd.length < 10 || eval.level == PasswordStrengthLevel.WEAK -> {
                    weakCount++
                    issues += VaultHealthIssue(
                        entryId = entry.id,
                        title = entry.title,
                        kind = PasswordIssueKind.SHORT,
                        entropyBits = eval.entropyBits
                    )
                }
                eval.level == PasswordStrengthLevel.STRONG || eval.level == PasswordStrengthLevel.EXCELLENT -> {
                    if (!isReused) strongCount++
                }
            }
        }

        val maxPenalty = logins.size * 100.0
        val rawPenalty = emptyCount * 45.0 + weakCount * 30.0 + reusedCount * 22.0
        val score = (100.0 - (rawPenalty / maxPenalty) * 100.0).toInt().coerceIn(0, 100)

        return VaultHealthReport(
            score = score,
            totalLogins = logins.size,
            weakCount = weakCount,
            reusedCount = reusedCount,
            emptyCount = emptyCount,
            strongCount = strongCount,
            issues = issues
        )
    }

    private fun calculatePoolSize(password: String): Int {
        var hasLower = false
        var hasUpper = false
        var hasDigit = false
        var hasSymbol = false
        for (ch in password) {
            when {
                ch.isLowerCase() -> hasLower = true
                ch.isUpperCase() -> hasUpper = true
                ch.isDigit() -> hasDigit = true
                else -> hasSymbol = true
            }
        }
        var pool = 0
        if (hasLower) pool += 26
        if (hasUpper) pool += 26
        if (hasDigit) pool += 10
        if (hasSymbol) pool += 32
        return pool
    }

    private fun hasRepeatedCharacters(value: String, minRun: Int): Boolean {
        if (value.length < minRun) return false
        var run = 1
        for (i in 1 until value.length) {
            if (value[i] == value[i - 1]) {
                run++
                if (run >= minRun) return true
            } else {
                run = 1
            }
        }
        return false
    }
}
