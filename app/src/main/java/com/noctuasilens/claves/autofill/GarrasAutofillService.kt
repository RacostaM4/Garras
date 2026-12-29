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
import com.noctuasilens.claves.domain.EmbeddedTotpGenerator
import com.noctuasilens.core.security.SensitiveClipboardHelper
import java.util.Locale

/**
 * Native 100% offline Android [AutofillService] for Garras.
 *
 * Fails closed: returns `null` when the vault is locked, when duress decoy mode
 * is active, when autofill is disabled in Garras settings, or when no entry
 * strictly matches the target package/domain.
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
        if (parsed.usernameIds.isEmpty() && parsed.passwordIds.isEmpty()) {
            callback.onSuccess(null)
            return
        }

        val target = AutofillTarget(
            packageName = parsed.packageName,
            webDomain = parsed.webDomain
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

    private data class ParsedForm(
        val packageName: String? = null,
        val webDomain: String? = null,
        val usernameIds: List<AutofillId> = emptyList(),
        val passwordIds: List<AutofillId> = emptyList()
    )

    private fun parseAssistStructure(structure: AssistStructure): ParsedForm {
        val usernameIds = mutableListOf<AutofillId>()
        val passwordIds = mutableListOf<AutofillId>()
        var foundDomain: String? = null
        val pkgName = structure.activityComponent?.packageName

        for (i in 0 until structure.windowNodeCount) {
            val root = structure.getWindowNodeAt(i).rootViewNode ?: continue
            traverseNode(
                node = root,
                usernameIds = usernameIds,
                passwordIds = passwordIds,
                onDomain = { domain ->
                    if (foundDomain == null && domain.isNotBlank()) {
                        foundDomain = domain
                    }
                }
            )
        }

        return ParsedForm(
            packageName = pkgName,
            webDomain = foundDomain,
            usernameIds = usernameIds,
            passwordIds = passwordIds
        )
    }

    private fun traverseNode(
        node: AssistStructure.ViewNode,
        usernameIds: MutableList<AutofillId>,
        passwordIds: MutableList<AutofillId>,
        onDomain: (String) -> Unit,
        depth: Int = 0,
        visitedCounter: IntArray = intArrayOf(0)
    ) {
        if (depth > 64 || visitedCounter[0] >= 2_000) return
        visitedCounter[0] += 1
        node.webDomain?.let { onDomain(it) }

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
                isPassword -> passwordIds += autofillId
                isUsername -> usernameIds += autofillId
            }
        }

        for (i in 0 until node.childCount) {
            if (visitedCounter[0] >= 2_000) break
            node.getChildAt(i)?.let { child ->
                traverseNode(child, usernameIds, passwordIds, onDomain, depth + 1, visitedCounter)
            }
        }
    }
}
