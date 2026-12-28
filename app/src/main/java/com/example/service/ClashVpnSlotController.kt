package com.example.service

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import com.example.MainActivity

/**
 * Starts or stops the real Android VPN slot (VpnService / TUN) of FlClashX
 * (`com.follow.clashx` / `com.follow.clashx.pre`) using its documented automation intent actions
 * (`com.follow.clashx.action.START` / `com.follow.clashx.action.STOP`), with fallback to legacy
 * `com.follow.clash.action.START` / `STOP` actions for compatibility with older forks and base FlClash.
 */
class ClashVpnSlotController(private val context: Context) {

    data class TriggerResult(
        val dispatched: Boolean,
        val resolvedIntent: Intent?,
        val clientLabel: String?,
        val errorMessage: String? = null,
    )

    data class ActionSpec(
        val action: String,
        val targetPackage: String?,
        val clientLabel: String,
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
        for (spec in buildActionSpecs(connect)) {
            val candidateIntent = Intent(spec.action).apply {
                if (spec.targetPackage != null) {
                    setPackage(spec.targetPackage)
                }
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                )
            }
            val resolved = runCatching { pm.resolveActivity(candidateIntent, 0) }.getOrNull()
            if (resolved != null) {
                return candidateIntent to spec.clientLabel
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
                errorMessage = "Не найден FlClashX для управления слотом VPN",
            )

        val (intent, label) = resolved
        val launchIntent = Intent(intent).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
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

    companion object {
        const val PKG_FLCLASHX = "com.follow.clashx"
        const val PKG_FLCLASHX_PRE = "com.follow.clashx.pre"
        const val PKG_FLCLASH = "com.follow.clash"

        const val ACTION_FLCLASHX_START = "com.follow.clashx.action.START"
        const val ACTION_FLCLASHX_STOP = "com.follow.clashx.action.STOP"
        const val ACTION_FLCLASH_START = "com.follow.clash.action.START"
        const val ACTION_FLCLASH_STOP = "com.follow.clash.action.STOP"

        fun buildActionSpecs(connect: Boolean): List<ActionSpec> {
            val flClashXAction = if (connect) ACTION_FLCLASHX_START else ACTION_FLCLASHX_STOP
            val flClashAction = if (connect) ACTION_FLCLASH_START else ACTION_FLCLASH_STOP

            return listOf(
                // 1. Official FlClashX control action targeted at main release package
                ActionSpec(
                    action = flClashXAction,
                    targetPackage = PKG_FLCLASHX,
                    clientLabel = "FlClashX",
                ),
                // 2. FlClashX pre-release package
                ActionSpec(
                    action = flClashXAction,
                    targetPackage = PKG_FLCLASHX_PRE,
                    clientLabel = "FlClashX",
                ),
                // 3. Generic FlClashX action (matches renamed forks/variants)
                ActionSpec(
                    action = flClashXAction,
                    targetPackage = null,
                    clientLabel = "FlClashX",
                ),
                // 4. FlClashX builds keeping legacy com.follow.clash.action.* intent actions
                ActionSpec(
                    action = flClashAction,
                    targetPackage = PKG_FLCLASHX,
                    clientLabel = "FlClashX",
                ),
                ActionSpec(
                    action = flClashAction,
                    targetPackage = PKG_FLCLASHX_PRE,
                    clientLabel = "FlClashX",
                ),
                // 5. Base FlClash fallback
                ActionSpec(
                    action = flClashAction,
                    targetPackage = PKG_FLCLASH,
                    clientLabel = "FlClash",
                ),
                ActionSpec(
                    action = flClashAction,
                    targetPackage = null,
                    clientLabel = "FlClash",
                ),
            )
        }
    }
}
