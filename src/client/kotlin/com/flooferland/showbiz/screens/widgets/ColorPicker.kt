package com.flooferland.showbiz.screens.widgets

import com.flooferland.showbiz.types.math.Color4
import com.flooferland.showbiz.types.math.Kelvin
import com.flooferland.showbiz.utils.ColorUtils
import com.flooferland.showbiz.utils.Extensions.bold
import com.flooferland.showbiz.utils.Extensions.formatDecimal
import com.flooferland.showbiz.utils.Extensions.italic
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.red
import com.flooferland.showbiz.utils.Extensions.underline
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.*
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors
import net.minecraft.util.FastColor
import java.awt.Color
import kotlin.math.roundToInt

class ColorPicker(x: Int, y: Int, width: Int = 180, height: Int = 60, defaultColor: Int? = null, defaultKelvin: Int? = null, defaultMode: Mode? = null) : AbstractContainerWidget(x, y, width, height, Component.empty()) {
    val pad get() = 2
    val sliderHeight get() = (height * 0.24).toInt()
    val modeButtonWidth get() = 10
    val kelvinRange get() = 3000..20000

    data class SliderData(val string: StringWidget, val slider: SliderWidget) {
        var visible: Boolean
            get() = string.visible && slider.visible
            set(value) {
                string.visible = value
                slider.visible = value
            }
        operator fun component3() = visible
    }
    enum class Mode { HSV, Kelvin }

    var sliderHue: SliderData
    var sliderSat: SliderData
    var sliderKel: SliderData
    var sliderVal: SliderData
    var modeHsv: Button
    var modeKel: Button

    var hexCode: EditBox
    var noSwitch: StringWidget

    val sliders = mutableListOf<SliderData>()
    val modeButtons = hashMapOf<Mode, Button>()
    val children = mutableListOf<AbstractWidget>()

    var allowedModes = Mode.entries.toMutableSet()
        set(value) {
            field = value
            if (mode !in value) mode = value.firstOrNull() ?: mode
            updateMode()
        }
    var prevMode: Mode? = null
    var mode: Mode = defaultMode ?: allowedModes.first()
    var kelvin: Int
        get() = (kelvinRange.first + (sliderKel.slider.value * (kelvinRange.last - kelvinRange.first))).roundToInt()
        set(value) {
            sliderKel.slider.value = (value - kelvinRange.first).toDouble() / (kelvinRange.last - kelvinRange.first)
            color = Kelvin.toColor(value)
        }
    var value: Float
        get() = sliderVal.slider.value.toFloat()
        set(value) { sliderVal.slider.value = value.toDouble() }
    var color: Int
        get() = when (mode) {
            Mode.HSV ->
                FastColor.ARGB32.color(255, Color.HSBtoRGB(sliderHue.slider.value.toFloat(), sliderSat.slider.value.toFloat(), sliderVal.slider.value.toFloat()))
            Mode.Kelvin ->
                FastColor.ARGB32.lerp(value, CommonColors.BLACK, Kelvin.toColor(kelvin))
        }
        set(packed) {
            val hsb = Color4.fromPacked(packed).toHSB()
            sliderHue.slider.value = hsb.h.toDouble()
            sliderSat.slider.value = hsb.s.toDouble()
            sliderVal.slider.value = hsb.b.toDouble()
            hexCode.value = ColorUtils.toHexRgb(color)
            updateHexCode(hexCode.value, forceUpdate = true)
        }

    val hexCodeTooltip get() = Tooltip.create("RGB hex code".literal)!!
    var hexCodeError: Throwable? = null

    fun addSlider(text: String, default: Double): SliderData {
        val textComp = text.first().toString().literal
        val textWidth = Minecraft.getInstance().font.width(textComp)
        val title = StringWidget(0, 0, textWidth, sliderHeight - pad, textComp, Minecraft.getInstance().font)
        title.tooltip = Tooltip.create(text.literal)
        val slider = SliderWidget(0, 0, width - (textWidth * 2) - (pad * 8) - modeButtonWidth, sliderHeight - pad, default) {
            // "condition is always false" my ass
            @Suppress("SENSELESS_COMPARISON")
            if (sliderHue == null || sliderSat == null || sliderVal == null) return@SliderWidget

            hexCode.value = ColorUtils.toHexRgb(color)
            updateHexCode(hexCode.value, forceUpdate = true)
        }
        val data = SliderData(title, slider)
        sliders += data
        children += title
        children += slider
        return data
    }
    fun addMode(text: String, pickerMode: Mode): Button {
        val button = Button.builder(text.first().toString().literal)
            {
                prevMode = mode
                mode = pickerMode
                update()
            }
            .tooltip(Tooltip.create("Switch to $text".literal))
            .build()
        modeButtons[pickerMode] = button
        children += button
        return button
    }

    init {
        sliderHue = addSlider("Hue", 0.0)
        sliderSat = addSlider("Saturation", 1.0)
        sliderKel = addSlider("Kelvin", 0.5)
        sliderVal = addSlider("Value", 1.0)
        modeHsv = addMode("HSV", Mode.HSV)
        modeKel = addMode("Kelvin", Mode.Kelvin)

        noSwitch = StringWidget("* Can't convert back from HSV".literal, Minecraft.getInstance().font)
        noSwitch.height = sliderHeight
        noSwitch.visible = false
        children += noSwitch

        hexCode = EditBox(Minecraft.getInstance().font, 60, 14, "RGB hex code".literal)
        hexCode.setFilter { true }
        hexCode.setFormatter { text, i ->
            if (hexCodeError != null) {
                text.literal.bold.italic.red.underline.visualOrderText
            } else {
                text.literal.withColor(Color4.fromPacked(color).lighten(0.1f).pack()).visualOrderText
            }
        }
        hexCode.setResponder(::updateHexCode)
        hexCode.tooltip = hexCodeTooltip
        hexCode.value = ColorUtils.toHexRgb(color)
        hexCode.setMaxLength((2 * 4) + 1)
        updateHexCode(hexCode.value, forceUpdate = true)
        children += hexCode

        color = defaultColor ?: defaultKelvin?.let { Kelvin.toColor(it) } ?: 0xffffff
        defaultKelvin?.let { kelvin = it }
        update()
    }

    fun update() {
        updateMode()
        updatePositions()
    }

    fun updateMode() {
        for ((mode, button) in modeButtons) {
            button.visible = mode in allowedModes
        }
        sliderVal.visible = true
        when (mode) {
            Mode.HSV -> {
                modeHsv.active = false
                modeKel.active = true
                hexCode.setEditable(true)
                noSwitch.visible = false

                sliderHue.visible = true
                sliderSat.visible = true
                sliderKel.visible = false
                if (prevMode == Mode.Kelvin)
                    color = Kelvin.toColor(kelvin)
            }
            Mode.Kelvin -> {
                modeHsv.active = true
                modeKel.active = false
                hexCode.setEditable(false)
                noSwitch.visible = Mode.HSV in allowedModes

                sliderHue.visible = false
                sliderSat.visible = false
                sliderKel.visible = true
            }
        }
    }

    fun updatePositions() {
        var yPos = y + pad
        for ((string, slider, visible) in sliders) {
            if (!visible) continue
            string.setPosition(x + pad, yPos)
            slider.setPosition(x + pad + string.width + pad, yPos)
            yPos += slider.height + pad
        }
        if (noSwitch.visible) {
            noSwitch.setPosition(x + pad, yPos)
            yPos += noSwitch.height
        }
        if (hexCode.visible) {
            hexCode.setPosition(x + pad, yPos)
        }

        yPos = y + pad
        for (button in modeButtons.values) {
            if (!visible) continue
            button.setPosition(x + (width - 10), yPos)
            button.setSize(modeButtonWidth, sliderHeight - pad)
            yPos += button.height + pad
        }
    }

    fun updateHexCode(text: String, forceUpdate: Boolean = false) {
        val text = '#' + text.removePrefix("#")
        val result = ColorUtils.fromHexRgb(text)
        if (result.getOrNull() == color && !forceUpdate) return

        result.onSuccess { value ->
            hexCodeError = null
            hexCode.tooltip = hexCodeTooltip
            if (color != value) {
                color = value
            }
        }
        result.onFailure { error ->
            hexCodeError = error
            hexCode.tooltip = Tooltip.create("ERROR:\n${error}".literal.red)
        }
    }

    override fun setX(x: Int) {
        super.setX(x)
        updatePositions()
    }
    override fun setY(y: Int) {
        super.setY(y)
        updatePositions()
    }

    override fun renderWidget(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        guiGraphics.fill(x, y, x + width, y + height, color)
        sliders.forEach { (string, slider, visible) ->
            if (!visible) return@forEach
            val font = Minecraft.getInstance().font
            val isKelvin = slider == sliderKel.slider
            string.render(guiGraphics, mouseX, mouseY, partialTick)
            slider.render(guiGraphics, mouseX, mouseY, partialTick)
            if (slider.isHovered) {
                val value: String = if (isKelvin) "$kelvin K" else "${(slider.value * 255).roundToInt().coerceIn(0, 255)} (${slider.value.formatDecimal()})"
                guiGraphics.renderTooltip(font, Component.literal(value), mouseX, mouseY)
            }
        }
        if (modeButtons.count { it.value.visible } > 1) modeButtons.values.forEach { button ->
            button.render(guiGraphics, mouseX, mouseY, partialTick)
        }
        noSwitch.render(guiGraphics, mouseX, mouseY, partialTick)
        hexCode.render(guiGraphics, mouseX, mouseY, partialTick)
    }

    override fun updateWidgetNarration(narrationElementOutput: NarrationElementOutput) {

    }

    override fun children() = children
}