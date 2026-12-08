package com.example.service

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.MainActivity

/**
 * Starts or stops the real Android VPN slot (VpnService / TUN) of Clash Mi (and compatible
 * Mihomo clients: FlClash, Clash Meta, Karing) using Clash Mi's documented external URL scheme
 * (`clash://disconnect?background=true` / `clash://connect?background=true`) or native control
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

    fun bringAppToFront(): Boolean {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
        }
        val options = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
        return runCatching {
            context.startActivity(intent, options)
            true
        }.getOrDefault(false)
    }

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
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION,
            )
        }
        val options = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()

        val launched = runCatching {
            context.startActivity(launchIntent, options)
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
            // 1. Official Clash Mi control scheme (`clash://connect|disconnect?background=true`) targeted at Clash Mi
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("clash", command)))
                    .setPackage(PKG_CLASH_MI)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                clientLabel = "Clash Mi",
            ),
            // 2. FlClash explicit control action
            CandidateIntent(
                intent = Intent(flClashAction)
                    .setPackage(PKG_FLCLASH)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "FlClash",
            ),
            // 3. Clash Meta for Android explicit control action
            CandidateIntent(
                intent = Intent(clashMetaAction)
                    .setPackage(PKG_CLASH_META)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clientLabel = "Clash Meta",
            ),
            // 4. Generic `clash://connect|disconnect?background=true` (matches forks/alternatives)
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("clash", command)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                clientLabel = "Clash Mi",
            ),
            // 5. Fallback `clashmi://` explicit package
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("clashmi", command)))
                    .setPackage(PKG_CLASH_MI)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                clientLabel = "Clash Mi",
            ),
            // 6. Karing fallback
            CandidateIntent(
                intent = Intent(Intent.ACTION_VIEW, Uri.parse(buildSchemeUri("karing", command)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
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
