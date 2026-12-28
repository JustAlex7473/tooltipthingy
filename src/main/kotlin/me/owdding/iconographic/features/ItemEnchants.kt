package me.owdding.iconographic.features

import me.owdding.chroma.gradient.textShader
import me.owdding.iconographic.ExtractableTooltipLine
import me.owdding.iconographic.Iconographic.id
import me.owdding.iconographic.TooltipLine
import me.owdding.iconographic.config.GradientColorOptionWidget
import me.owdding.iconographic.config.categories.misc.MiscConfig
import me.owdding.iconographic.config.categories.visuals.EnchantsConfig
import me.owdding.iconographic.font
import me.owdding.iconographic.system.RegisterFeature
import me.owdding.iconographic.system.Result
import me.owdding.iconographic.system.TooltipFeature
import me.owdding.iconographic.utils.RemoteStrings
import me.owdding.iconographic.utils.chat.DisplayColor
import me.owdding.ktmodules.Module
import me.owdding.lib.repo.EnchantmentRepoData
import me.owdding.lib.utils.strings.StringGroup.Companion.resolve
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FontDescription
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style
import net.minecraft.util.ARGB
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypes
import tech.thatgravyboat.skyblockapi.api.datatype.getData
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId.Companion.getSkyBlockId
import tech.thatgravyboat.skyblockapi.helpers.McFont
import tech.thatgravyboat.skyblockapi.utils.extentions.parseRomanOrArabic
import tech.thatgravyboat.skyblockapi.utils.extentions.toRomanNumeral
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextBuilder.append
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color
import tech.thatgravyboat.skyblockapi.utils.text.TextUtils.isEmpty
import java.util.*

@Module
@RegisterFeature
data object ItemEnchants : TooltipFeature() {
    override val enabled: Boolean get() = EnchantsConfig.enabled
    override val priority: Int = 15

    private val group = RemoteStrings.resolve()
    private val singleEnchantMatcher by group.componentRegex("(?<=^|, )(?<name>[A-Z][A-Za-z'-]* (?:[A-Za-z'-]* )*)(?<lvl>[MDCLXVI]+)(?<stacking> [\\d.,]+)?,?\\b")
    private val enchantLineRegex by group.componentRegex("(?:[A-Z][A-Za-z'-]* (?:[A-Za-z'-]* )*[MDCLXVI]+(?:, )?)+(?: [\\d.,+]+)?")

    private fun Component.isEnchantmentLine() = enchantLineRegex.matches(this)

    override fun ItemStack.applies(): Boolean {
        return getData(DataTypes.ENCHANTMENTS)?.isNotEmpty() ?: false
    }

    override fun ItemStack.modifyEntries(list: MutableList<TooltipLine>, previousResult: Result?): Result = withComponentMerger(list) {
        if (!hasNext { it.isEnchantmentLine() }) return@withComponentMerger Result.unmodified
        addUntil {
            it.isEnchantmentLine()
        }

        var modified = false
        val enchants = mutableListOf<EnchantLine>()
        val skyblockId = getSkyBlockId()
        while (canRead() && !peek().isEmpty()) {
            val line = read()
            if (line.isEnchantmentLine()) {
                singleEnchantMatcher.replace(line) { enchantMatch ->
                    val name = enchantMatch["name"]!!
                    val lvl = enchantMatch["lvl"]!!
                    val stackingProgress = enchantMatch["stacking"]?.string?.trim()
                    val enchantName = name.string.trim()
                    val enchantLevel = lvl.string.parseRomanOrArabic()
                    val data = EnchantmentRepoData.data.find { it.name == enchantName }
                    val unlocked = name.color != TextColor.GRAY
                    val ultimate = data?.isUltimate ?: false
                    val maxLevel = data?.perItemOverrides[skyblockId] ?: data?.maxLevel
                    val isMaxed = maxLevel == enchantLevel

                    enchants += EnchantLine(
                        enchantName,
                        enchantLevel,
                        unlocked,
                        ultimate,
                        isMaxed,
                        // TODO: add config option to show stacking progress even after maxed
                        stackingProgress,
                    )

                    modified = true
                    Component.empty()
                }
            } else {
                enchants.lastOrNull()?.description?.add(line)
            }
        }
        readSafe()

        if (enchants.isNotEmpty()) originalMerger.add(EnchantLines(enchants))
        return@withComponentMerger modified.asResult()
    }

    class EnchantLine(
        val enchantment: String,
        val level: Int,
        val unlocked: Boolean,
        val ultimate: Boolean,
        val isMaxed: Boolean,
        val stackingProgress: String? = null,
        var description: MutableList<Component> = mutableListOf(),
    ) {
        fun toComponent() = fromLevelAndName(
            enchantmentName = enchantment,
            nameColor = getEnchantmentNameColor(),
            level = level,
            levelColor = when {
                !unlocked -> EnchantsConfig.lockedLevelColor
                isMaxed -> EnchantsConfig.maxLevelColor
                else -> EnchantsConfig.normalLevelColor
            },
            roman = EnchantsConfig.roman,
            stackingProgress = stackingProgress,
        )

        private fun getEnchantmentNameColor(): GradientColorOptionWidget.OptionState {
            return if (ultimate) {
                EnchantsConfig.ultimateNameColor
            } else {
                when {
                    !unlocked -> EnchantsConfig.lockedNameColor
                    isMaxed -> EnchantsConfig.maxNameColor
                    else -> EnchantsConfig.normalNameColor
                }
            }
        }
    }

    fun List<EnchantLine>.compose(): List<List<Component>> {
        if (this.any { it.description.isNotEmpty() }) {
            val result = mutableListOf<List<Component>>()
            for (enchant in this) {
                result += listOf(enchant.toComponent())
                if (enchant.description.isNotEmpty()) {
                    result.addAll(enchant.description.chunked(1))
                }
            }
            return result
        } else {
            return this.map { it.toComponent() }.chunked(3)
        }
    }

    data class EnchantLines(val enchants: List<EnchantLine>) : ExtractableTooltipLine {
        val lines = enchants.compose()
        override fun extract(graphics: GuiGraphicsExtractor, totalWidth: Int, x: Int, y: Int) {
            var currentY = y + BORDER - 4
            lines.forEach { line ->
                val lineWidth = line.sumOf { font.width(it) } + (line.size - 1) * HORIZONTAL_PADDING + 2 * BORDER
                var currentX = if (EnchantsConfig.center) x + (totalWidth / 2) - (lineWidth / 2) else x + BORDER
                for (enchant in line) {
                    graphics.text(font, enchant, currentX, currentY, -1)
                    currentX += font.width(enchant) + HORIZONTAL_PADDING
                }
                currentY += height + VERTICAL_PADDING
            }
        }

        override fun getWidth(font: Font): Int = lines.maxOf { line ->
            line.sumOf { font.width(it) } + (line.size - 1) * HORIZONTAL_PADDING + 2 * BORDER
        }

        override fun getHeight(font: Font): Int = lines.size * (height + VERTICAL_PADDING) - VERTICAL_PADDING + 2 * BORDER
    }


    const val HORIZONTAL_PADDING = 3
    const val VERTICAL_PADDING = 2
    const val BORDER = 2
    val height get() = if (EnchantsConfig.smallText) 9 else 11

    const val OPEN_TAG = "\uE900\uE910"
    val TAG_MAP = TreeMap(
        mapOf(
            24 to "\uE907\uE910",
            6 to "\uE904\uE910",
            3 to "\uE903\uE910",
            2 to "\uE902\uE910",
            1 to "\uE901\uE910",
        ),
    )
    const val CLOSE_TAG = "\uE905\uE910"
    const val MID_TAG = "\uE906\uE911"
    val NEGATIVE_SPACE_MAP = TreeMap(
        mapOf(
            24 to "\uE915",
            12 to "\uE914",
            6 to "\uE913",
            3 to "\uE912",
            2 to "\uE911",
            1 to "\uE910",
        ),
    )
    val SPACE_MAP = TreeMap(
        mapOf(
            2 to "\uE917",
            1 to "\uE916",
        ),
    )

    private fun space(pixelCount: Int): String {
        return buildString {
            if (pixelCount < 0) {
                var remaining = -pixelCount
                while (remaining > 0) {
                    val (key, value) = NEGATIVE_SPACE_MAP.floorEntry(remaining)
                    remaining -= key
                    append(value)
                }
            } else {
                var remaining = pixelCount
                while (remaining > 0) {
                    val (key, value) = SPACE_MAP.floorEntry(remaining)
                    remaining -= key
                    append(value)
                }
            }
        }
    }

    private fun background(pixelCount: Int): String {
        return buildString {
            var remaining = pixelCount
            while (remaining > 0) {
                val (key, value) = TAG_MAP.floorEntry(remaining)
                remaining -= key
                append(value)
            }
        }
    }

    val smallFont = FontDescription.Resource(id("enchantment_tags_mc5"))
    val normalFont = FontDescription.Resource(id("enchantment_tags"))
    fun font() = if (EnchantsConfig.smallText) smallFont else normalFont

    fun fromLevelAndName(
        enchantmentName: String,
        nameColor: GradientColorOptionWidget.OptionState,
        level: Int,
        levelColor: GradientColorOptionWidget.OptionState,
        roman: Boolean = false,
        stackingProgress: String? = null,
    ): Component {
        val levelTag = tagFromLevel(level, levelColor, roman)
        val stackingProgress = tagFromStackingProgress(stackingProgress)

        if (!EnchantsConfig.nameBackground) {
            return Text.of(enchantmentName) {
                withStyle(Style.EMPTY.withFont(font()))
                applyGradientConfig(nameColor)

                append(space(2))
                append(levelTag)
                if (stackingProgress != null) {
                    append(space(2)).append(stackingProgress)
                }
            }
        }

        val nameComponent = Component.literal(enchantmentName)
            .withStyle(
                Style.EMPTY
                    .withShadowColor(ARGB.scaleRGB(0xbfffffff.toInt(), 0.25f))
                    .withFont(font())
                    .withColor(DisplayColor.WHITE)
                    .withBold(false)
            )
        val innerTextWidth = McFont.width(nameComponent) + 2
        val textBackground = buildString {
            append(OPEN_TAG)
            append(background(innerTextWidth))
            append(space(-innerTextWidth))
        }

        return Text.of(textBackground) {
            withStyle(Style.EMPTY.withFont(font()))
            applyGradientConfig(nameColor)

            append(nameComponent)
            append(space(2))
            append(MID_TAG)
            append(levelTag)

            if (stackingProgress != null) {
                append(space(-1))
                append {
                    applyGradientConfig(levelColor)
                    background(2)
                }
                append(stackingProgress)
            }
        }
    }

    private fun MutableComponent.applyGradientConfig(state: GradientColorOptionWidget.OptionState) {
        when (state.colors.size) {
            0 -> color = DisplayColor.BLACK
            1 -> color = state.colors.first()
            else -> textShader = state.asGradientShader
        }
    }

    // TODO: custom colors
    fun tagFromStackingProgress(progress: String?): Component? {
        if (progress == null || !EnchantsConfig.stackingProgress) return null
        val shouldBackground = EnchantsConfig.nameBackground
        val textColor = if (shouldBackground) DisplayColor.WHITE else DisplayColor.DARK_GRAY

        val innerText = Component.literal(progress)
            .withStyle(
                Style.EMPTY
                    .withShadowColor(ARGB.scaleRGB(0xbfffffff.toInt(), 0.25f))
                    .withFont(font())
                    .withColor(textColor),
            )

        if (!shouldBackground) {
            return innerText
        }
        val innerTextWidth = McFont.width(innerText)
        val textBackground = buildString {
            append(OPEN_TAG)
            append(background(innerTextWidth))
            append(space(-innerTextWidth))
        }
        return Component.literal(textBackground)
            .withStyle(
                Style.EMPTY
                    .withFont(font())
                    .withColor(DisplayColor.DARK_GRAY),
            )
            .append(innerText)
            .append(CLOSE_TAG)
    }

    fun tagFromLevel(level: Int, color: GradientColorOptionWidget.OptionState, roman: Boolean = false): Component {
        val levelString = if (roman) {
            if (level >= 4000) "TOO_HIGH_NUMBER"
            else if (level == 0) "O"
            else level.toRomanNumeral(true)
        } else level.toString()
        val innerText = Component.literal(levelString)
            .withStyle(
                Style.EMPTY
                    .withShadowColor(ARGB.scaleRGB(0xbfffffff.toInt(), 0.25f))
                    .withFont(font())
                    .withColor(DisplayColor.WHITE)
            )

        val innerTextWidth = McFont.width(innerText)
        val textBackground = buildString {
            append(OPEN_TAG)
            append(background(innerTextWidth))
            append(space(-innerTextWidth))
        }

        return Text.of(textBackground) {
            withStyle(Style.EMPTY.withFont(font()))
            applyGradientConfig(color)

            append(innerText)
            append(CLOSE_TAG)
        }
    }
}
