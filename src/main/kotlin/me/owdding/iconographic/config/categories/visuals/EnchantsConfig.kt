package me.owdding.iconographic.config.categories.visuals

import com.teamresourceful.resourcefulconfig.api.types.options.TranslatableValue
import com.teamresourceful.resourcefulconfigkt.api.CategoryKt
import me.owdding.iconographic.config.AutoTranslated
import me.owdding.iconographic.config.GradientColorOption.Companion.gradientColor
import me.owdding.iconographic.utils.chat.DisplayColor

object EnchantsConfig : CategoryKt("enchants"), AutoTranslated {
    override val translationBase: String = "iconographic.config.visuals.enchants"
    override val name: TranslatableValue = Translated(translationBase)

    val enabled by autoBoolean(true)
    val roman by autoBoolean(true)
    val smallText by autoBoolean(true)
    val nameBackground by autoBoolean(false)
    val center by autoBoolean(true)
    val stackingProgress by autoBoolean(true)

    init { autoSeparator("name_color") }

    val ultimateNameColor by gradientColor(DisplayColor.LIGHT_PURPLE)
    val maxNameColor by gradientColor(DisplayColor.BLUE)
    val normalNameColor by gradientColor(DisplayColor.BLUE)
    val lockedNameColor by gradientColor(DisplayColor.GRAY)

    init { autoSeparator("level_color") }

    val maxLevelColor by gradientColor(DisplayColor.GOLD)
    val normalLevelColor by gradientColor(DisplayColor.BLUE)
    val lockedLevelColor by gradientColor(DisplayColor.GRAY)
}
