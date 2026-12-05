package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "diagnostic_history")
data class DiagnosticHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val networkSsid: String?,
    val gatewayIp: String?,
    val internetReachable: Boolean,
    val gatewayReachable: Boolean,
    val dnsResolved: Boolean,
    val averageLatencyMs: Long?,
    val checksJson: String,
    val tipsJson: String
)

@Entity(tableName = "discovered_routers")
data class DiscoveredRouterEntity(
    @PrimaryKey val id: String,
    val brand: String?,
    val model: String?,
    val firmwareVersion: String?,
    val gatewayIp: String?,
    val macAddress: String?,
    val manufacturerFromOui: String?,
    val confidence: String,
    val adapterId: String,
    val managementUrl: String?,
    val supportsHttps: Boolean,
    val serverBanner: String?,
    val detectedAtMs: Long
)
