package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.NetworkTransport
import com.example.data.model.WhitelistStatus

@Entity(tableName = "check_logs")
data class CheckLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val status: String,
    val transport: String,
    val targetHost: String,
    val latencyMs: Long?,
    val baselineHost: String = "ya.ru",
    val baselineLatencyMs: Long? = null,
    val baselineReachable: Boolean? = null,
    val isVpnDetected: Boolean,
    val isStatusChange: Boolean,
    val detail: String,
) {
    fun parsedStatus(): WhitelistStatus = WhitelistStatus.fromStored(status)
    fun parsedTransport(): NetworkTransport = NetworkTransport.fromStored(transport)
}
