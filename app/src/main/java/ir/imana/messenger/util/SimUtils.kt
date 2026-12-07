package ir.imana.messenger.util

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.telephony.SubscriptionManager

data class SimInfo(
    val id: Int,
    val slotIndex: Int,
    val label: String,
)

object SimUtils {

    fun isDefaultSmsApp(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            false
        }
    } catch (_: Throwable) {
        false
    }


    fun availableSims(context: Context): List<SimInfo> = try {
        val manager = context.getSystemService(SubscriptionManager::class.java)
        val list = manager?.activeSubscriptionInfoList ?: emptyList()
        list.mapIndexed { index, info ->
            val slot = try {
                info.simSlotIndex
            } catch (_: Throwable) {
                index
            }
            val name = info.displayName?.toString()?.takeIf { it.isNotBlank() }
                ?: info.carrierName?.toString()?.takeIf { it.isNotBlank() }
                ?: "سیم‌کارت ${index + 1}"
            SimInfo(info.subscriptionId, slot, name)
        }
    } catch (_: Throwable) {
        emptyList()
    }

    @Suppress("DEPRECATION")
    fun defaultSmsSubscriptionId(context: Context): Int = try {
        SubscriptionManager.getDefaultSmsSubscriptionId()
    } catch (_: Throwable) {
        -1
    }
}
