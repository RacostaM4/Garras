package com.noctuasilens.claves.autofill

import android.app.assist.AssistStructure
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import com.noctuasilens.claves.R
import java.util.Locale

/**
 * Native 100% offline Android [AutofillService] for Garras.
 *
 * Fails closed: returns `null` when the vault is locked, when duress decoy mode
 * is active, when autofill is disabled in Garras settings, when multiple distinct
 * domains appear in the same request, or when no entry strictly matches the target
 * package/domain/scheme.
 */
class GarrasAutofillService : AutofillService() {

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        if (cancellationSignal.isCanceled || GarrasVaultMemoryBridge.isDuressModeActive()) {
            callback.onSuccess(null)
            return
        }

        val latestContext = request.fillContexts.lastOrNull()
        val structure = latestContext?.structure
        if (structure == null) {
            callback.onSuccess(null)
            return
        }

        val parsed = parseAssistStructure(structure)
        if (parsed.hasDomainConflict || (parsed.usernameIds.isEmpty() && parsed.passwordIds.isEmpty())) {
            callback.onSuccess(null)
            return
        }

        val target = AutofillTarget(
            packageName = parsed.packageName,
            webDomain = parsed.webDomain,
            webScheme = parsed.webScheme
        )
        val matches = GarrasVaultMemoryBridge.findMatches(target)
        if (matches.isEmpty()) {
            callback.onSuccess(null)
            return
        }

        val fallbackLabel = getString(R.string.autofill_username_fallback)
        val responseBuilder = FillResponse.Builder()
        var addedDatasets = 0

        for (entry in matches) {
            // Never silently write TOTP secrets to the system clipboard during onFillRequest
            // before explicit user interaction; surface a discreet indicator badge instead.
            val totpBadge = if (entry.totpSecret.isNotBlank()) " · 2FA" else ""
            val subtitle = entry.username.ifBlank { fallbackLabel }
            val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_2).apply {
                setTextViewText(android.R.id.text1, entry.title.ifBlank { subtitle })
                setTextViewText(android.R.id.text2, "$subtitle$totpBadge · Garras")
            }

            val datasetBuilder = Dataset.Builder()
            var hasField = false

            if (entry.username.isNotBlank()) {
                for (id in parsed.usernameIds) {
                    @Suppress("DEPRECATION")
                    datasetBuilder.setValue(id, AutofillValue.forText(entry.username), presentation)
                    hasField = true
                }
            }
            if (entry.password.isNotBlank()) {
                for (id in parsed.passwordIds) {
                    @Suppress("DEPRECATION")
                    datasetBuilder.setValue(id, AutofillValue.forText(entry.password), presentation)
                    hasField = true
                }
            }

            if (hasField) {
                responseBuilder.addDataset(datasetBuilder.build())
                addedDatasets++
            }
        }

        if (addedDatasets == 0) {
            callback.onSuccess(null)
        } else {
            callback.onSuccess(responseBuilder.build())
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        // Explicit vault-only saving: never silently write unauthenticated credentials.
        callback.onSuccess()
    }

    private data class DiscoveredField(
        val id: AutofillId,
        val webDomain: String?,
        val webScheme: String?
    )

    private data class ParsedForm(
        val packageName: String? = null,
        val webDomain: String? = null,
        val webScheme: String? = null,
        val usernameIds: List<AutofillId> = emptyList(),
        val passwordIds: List<AutofillId> = emptyList(),
        val hasDomainConflict: Boolean = false
    )

    private fun parseAssistStructure(structure: AssistStructure): ParsedForm {
        val usernameFields = mutableListOf<DiscoveredField>()
        val passwordFields = mutableListOf<DiscoveredField>()
        val visitedCounter = intArrayOf(0)
        val pkgName = structure.activityComponent?.packageName
        val windowCount = structure.windowNodeCount.coerceAtMost(MAX_WINDOWS)

        for (i in 0 until windowCount) {
            if (visitedCounter[0] >= MAX_VISITED_NODES) break
            val root = structure.getWindowNodeAt(i).rootViewNode ?: continue
            traverseNode(
                node = root,
                currentDomain = null,
                currentScheme = null,
                usernameFields = usernameFields,
                passwordFields = passwordFields,
                depth = 0,
                visitedCounter = visitedCounter
            )
        }

        val allFields = usernameFields + passwordFields
        val distinctDomains = allFields.mapNotNull { it.webDomain }.toSet()
        val hasMixedWebAndNative = distinctDomains.isNotEmpty() && allFields.any { it.webDomain == null }
        val hasDomainConflict = distinctDomains.size > 1 || hasMixedWebAndNative

        val distinctSchemes = allFields.mapNotNull { it.webScheme }.toSet()
        val effectiveScheme = when {
            distinctSchemes.contains("http") -> "http"
            else -> distinctSchemes.firstOrNull()
        }

        return ParsedForm(
            packageName = pkgName,
            webDomain = distinctDomains.singleOrNull(),
            webScheme = effectiveScheme,
            usernameIds = usernameFields.map { it.id },
            passwordIds = passwordFields.map { it.id },
            hasDomainConflict = hasDomainConflict
        )
    }

    private fun traverseNode(
        node: AssistStructure.ViewNode,
        currentDomain: String?,
        currentScheme: String?,
        usernameFields: MutableList<DiscoveredField>,
        passwordFields: MutableList<DiscoveredField>,
        depth: Int = 0,
        visitedCounter: IntArray
    ) {
        if (depth > MAX_DEPTH || visitedCounter[0] >= MAX_VISITED_NODES) return
        visitedCounter[0] += 1

        val rawNodeDomain = node.webDomain?.takeIf { it.isNotBlank() }
        val normalizedNodeDomain = rawNodeDomain?.let {
            AutofillTargetMatcher.normalizeDomain(it) ?: it.trim().lowercase(Locale.US)
        }
        val nodeScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            node.webScheme?.takeIf { it.isNotBlank() }?.trim()?.lowercase(Locale.US)
        } else {
            null
        }
        val effectiveDomain = normalizedNodeDomain ?: currentDomain
        val effectiveScheme = if (normalizedNodeDomain != null) nodeScheme else (nodeScheme ?: currentScheme)

        val autofillId = node.autofillId
        if (autofillId != null && node.autofillType == View.AUTOFILL_TYPE_TEXT) {
            val hints = node.autofillHints.orEmpty().map { it.lowercase(Locale.US) }
            val hintText = node.hint?.lowercase(Locale.US).orEmpty()
            val idEntry = node.idEntry?.lowercase(Locale.US).orEmpty()
            val htmlType = node.htmlInfo?.attributes
                ?.firstOrNull { it.first.equals("type", ignoreCase = true) }
                ?.second?.lowercase(Locale.US).orEmpty()

            val variation = node.inputType and InputType.TYPE_MASK_VARIATION
            val isPasswordInput = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD

            val isEmailInput = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS

            val isPassword = hints.any { it.contains("password") } ||
                isPasswordInput ||
                htmlType == "password" ||
                hintText.contains("password") ||
                hintText.contains("contraseña") ||
                idEntry.contains("password")

            val isUsername = !isPassword && (
                hints.any { it.contains("username") || it.contains("email") } ||
                    isEmailInput ||
                    htmlType == "email" ||
                    hintText.contains("email") ||
                    hintText.contains("correo") ||
                    hintText.contains("usuario") ||
                    hintText.contains("username") ||
                    idEntry.contains("username") ||
                    idEntry.contains("email") ||
                    idEntry.contains("user")
                )

            when {
                isPassword -> passwordFields += DiscoveredField(autofillId, effectiveDomain, effectiveScheme)
                isUsername -> usernameFields += DiscoveredField(autofillId, effectiveDomain, effectiveScheme)
            }
        }

        for (i in 0 until node.childCount) {
            if (visitedCounter[0] >= MAX_VISITED_NODES) break
            node.getChildAt(i)?.let { child ->
                traverseNode(
                    node = child,
                    currentDomain = effectiveDomain,
                    currentScheme = effectiveScheme,
                    usernameFields = usernameFields,
                    passwordFields = passwordFields,
                    depth = depth + 1,
                    visitedCounter = visitedCounter
                )
            }
        }
    }

    companion object {
        private const val MAX_WINDOWS = 20
        private const val MAX_DEPTH = 64
        private const val MAX_VISITED_NODES = 2_000
    }
}
