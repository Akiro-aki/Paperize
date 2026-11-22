package com.anthonyla.paperize.core

/** Order of the wallpaper queue while shuffle is off. */
enum class RotationOrder {
    CUSTOM,
    NAME_ASC,
    NAME_DESC,
    DATE_ADDED_ASC,
    DATE_ADDED_DESC,
    DATE_MODIFIED_ASC,
    DATE_MODIFIED_DESC;

    companion object {
        /** [CUSTOM] is the album order every album rotated in before this setting existed. */
        fun fromString(value: String?): RotationOrder =
            entries.find { it.name.equals(value, ignoreCase = true) } ?: CUSTOM
    }
}
