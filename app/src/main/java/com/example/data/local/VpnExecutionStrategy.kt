package com.example.data.local

enum class VpnExecutionStrategy(val key: String) {
    SMART_UI_CLICK("SMART_UI_CLICK"),
    GEMINI_VISION_CLICK("GEMINI_VISION_CLICK"),
    DIRECT_INTENT("DIRECT_INTENT"),
    QUICK_SETTINGS_TILE("QUICK_SETTINGS_TILE");

    companion object {
        fun fromKey(key: String?): VpnExecutionStrategy =
            entries.firstOrNull { it.key == key } ?: SMART_UI_CLICK
    }
}
