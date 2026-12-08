package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Starts or stops the real Android VPN slot (VpnService / TUN) of Clash Mi (and compatible
 * Mihomo clients: FlClash, Clash Meta, Karing) using their official deep-link URL schemes
 * (`clashmi://disconnect?background=true` / `clashmi://connect?background=true`) or control
 * activity actions.
 */
class ClashVpnSlotController(private val context: Context) {

    data class TriggerResult(
        val dispatched: Boolean,
        val resolvedIntent: Intent?,
        val clientLabel: String?,
        val errorMessage: String? = null,
    )

    fun triggerDisconnect(): TriggerResult = triggerAction(connect = false)

    fun triggerConnect(): TriggerResult = triggerAction(connect = true)

    fun resolveIntent(connect: Boolean): Pair<Intent, String>? {
        val pm = context.packageManager
        for (candidate in buildCandidateIntents(connect)) {
            val resolved = runCatching { pm.resolveActivity(candidate.intent, 0) }.getOrNull()
            if (resolved != null) {
                return candidate.intent to candidate.clientLabel
            }
        }
        return null
    }

    private fun triggerAction(connect: Boolean): TriggerResult {
        val resolved = resolveIntent(connect)
            ?: return TriggerResult(
                dispatched = false,
                resolvedIntent = null,
                clientLabel = null,
                errorMessage = "Не найден Clash Mi / совместимый клиент для управления слотом VPN",
            )

        val (intent, label) = resolved
        val launchIntent = Intent(intent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val launched = runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)

        return TriggerResult(
            dispatched = launched,
            resolvedIntent = launchIntent,
            clientLabel = label,
            errorMessage = if (launched) null else "Система ограничила фоновый запуск $label",
        )
    }

    private data class CandidateIntent(
        val intent: Intent,
        val clientLabel: String,
    )

    private fun buildCandidateIntents(connect: Boolean): List<CandidateIntent> {
        val command = if (connect) "connect" else "disconnect"
        val flClashAction = if (connect) {
            "com.follow.clash.action.START"
        } else {
            "com.follow.clash.action.STOP"
        }
        val clashMetaAction = if (connect) {
            "com.github.metacubex.clash.meta.action.START_CLASH"
        } else {
            "com.github.metacubex.clash.meta.action.STOP_CLASH"
        }

        return listOf(
            // 1. Clash Mi explicit package with clashmi:// scheme
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("clashmi", command)))
                    .setPackage(PKG_CLASH_MI)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "Clash Mi",
            ),
            // 2. Clash Mi explicit package with clash:// scheme
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("clash", command)))
                    .setPackage(PKG_CLASH_MI)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "Clash Mi",
            ),
            // 3. Any handler for clashmi://
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("clashmi", command)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "Clash Mi",
            ),
            // 4. FlClash explicit action
            CandidateIntent(
                intent = Intent(flClashAction)
                    .setPackage(PKG_FLCLASH)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "FlClash",
            ),
            // 5. Clash Meta for Android explicit action
            CandidateIntent(
                intent = Intent(clashMetaAction)
                    .setPackage(PKG_CLASH_META)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "Clash Meta",
            ),
            // 6. Any handler for clash://
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("clash", command)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "Clash",
            ),
            // 7. Karing fallback
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("karing", command)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "Karing",
            ),
        )
    }

    companion object {
        const val PKG_CLASH_MI = "com.nebula.clashmi"
        const val PKG_FLCLASH = "com.follow.clash"
        const val PKG_CLASH_META = "com.github.metacubex.clash.meta"

        fun buildSchemeUri(scheme: String, command: String): String {
            return "$scheme://$command?background=true"
        }
    }
}
