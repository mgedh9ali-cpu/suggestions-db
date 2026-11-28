package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notification_rules")
data class NotificationRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val ruleName: String,
    val sourceAppPackage: String, // "*" matches all messaging/SMS apps
    val keywordOrRegex: String,
    val extractOtpToClipboard: Boolean = true,
    val autoReplyEnabled: Boolean = false,
    val useGeminiSmartReply: Boolean = false,
    val staticReplyTemplate: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
