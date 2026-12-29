package me.owdding.iconographic.config.categories.farming

import com.teamresourceful.resourcefulconfig.api.types.options.TranslatableValue
import com.teamresourceful.resourcefulconfigkt.api.CategoryKt
import me.owdding.iconographic.config.AutoTranslated
import me.owdding.iconographic.config.categories.fishing.FishingConfig

object FarmingConfig: CategoryKt("farming"), AutoTranslated {
    override val translationBase: String = "iconographic.config.farming"
    override val name: TranslatableValue = Translated(FishingConfig.translationBase)

    val toolLevelBar by autoBoolean(true)

}
