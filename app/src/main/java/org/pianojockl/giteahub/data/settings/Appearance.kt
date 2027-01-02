package org.pianojockl.giteahub.data.settings

/** Catppuccin flavour selection. SYSTEM follows the device light/dark setting. */
enum class AppThemeMode {
    SYSTEM,
    LATTE,
    MOCHA,
    MACCHIATO,
    FRAPPE,
    AMOLED;

    companion object {
        fun fromStorage(value: String?): AppThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

/** Accent colour used for primary actions and selection. */
enum class AppAccent {
    MAUVE,
    TEAL,
    SKY,
    GREEN,
    PEACH,
    PINK,
    LAVENDER,
    ROSEWATER,
    FLAMINGO;

    companion object {
        fun fromStorage(value: String?): AppAccent =
            entries.firstOrNull { it.name == value } ?: MAUVE
    }
}
