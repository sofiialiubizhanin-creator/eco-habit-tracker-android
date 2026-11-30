package com.ecohabit.app.ui.common

import androidx.annotation.StringRes
import com.ecohabit.app.R
import com.ecohabit.app.domain.EcoCategory

/** Shared by the Analyze and History screens. */
@StringRes
internal fun categoryName(category: EcoCategory): Int = when (category) {
    EcoCategory.TRANSPORT -> R.string.category_transport
    EcoCategory.WASTE -> R.string.category_waste
    EcoCategory.WATER -> R.string.category_water
    EcoCategory.ENERGY -> R.string.category_energy
    EcoCategory.FOOD -> R.string.category_food
    EcoCategory.OTHER -> R.string.category_other
}

internal fun categoryEmoji(category: EcoCategory): String = when (category) {
    EcoCategory.TRANSPORT -> "🚲"
    EcoCategory.WASTE -> "♻️"
    EcoCategory.WATER -> "💧"
    EcoCategory.ENERGY -> "💡"
    EcoCategory.FOOD -> "🥗"
    EcoCategory.OTHER -> "🌱"
}
