package com.flooferland.showbiz.screens

import com.flooferland.bizlib.bits.BitChartStore
import com.flooferland.bizlib.bits.Coords3
import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.screens.widgets.TextViewWidget
import com.flooferland.showbiz.types.ResourceId
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.green
import com.flooferland.showbiz.utils.Extensions.italic
import com.flooferland.showbiz.utils.Extensions.lighterGray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.yellow
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors

class BotInspectScreen(val botId: ResourceId, val parent: Screen?) : Screen("Bot '${botId}'".literal + " (note that not everything is included)".literal.italic.lighterGray) {
    lateinit var viewWidget: TextViewWidget

    override fun init() {
        viewWidget = TextViewWidget(0, 0, width, height)
        addRenderableWidget(viewWidget)

        val bot = ShowbizClient.bots[botId] ?: run {
            onClose()
            return
        }
        val files = mutableMapOf<String, MutableList<TextViewWidget.Line>>()

        // Bitmap file
        // This is SO ugly but whatever
        val bitmapFile = mutableListOf<TextViewWidget.Line>()
        for ((map, bits) in bot.bitmap.bits) {
            val bitmap = BitChartStore.get(map)
            for ((bit, data) in bits) {
                val fixtureName = data.name ?: "??"
                val bitName = bitmap?.fixture(fixtureName)?.bitsToNames[bit]
                var header = "$map:$bit".literal.yellow
                bitName?.let { bitName ->
                    header += (" ($fixtureName:$bitName)").literal.gray
                }
                var text = "{\n".literal

                text += "\tflow: ".literal.lighterGray + run {
                    val flow = data.flow?.let {
                        "in:${it.flowIn}".literal + " " + "out:${it.flowOut}".literal + " " + "accel_in:${it.gravityIn}".literal + " " + "accel_out:${it.gravityOut}".literal
                    }
                    ((flow ?: data.oldFlow?.speed?.toString()?.literal ?: "null".literal))
                } + "\n"
                fun addCoords(name: String, target: String, coords: Coords3) {
                    text += "\t$name: ".literal.lighterGray + "\"$target\" ".literal.green + "x:${coords.x} " + "y:${coords.y} " + "z:${coords.z}" + "\n"
                }

                for (v in data.moves) addCoords("move", v.bone, v.target)
                for (v in data.rotates) addCoords("rotate", v.bone, v.target)
                for (v in data.scales) addCoords("scale", v.bone, v.target)
                for (anim in data.anim) {
                    text += "\tanim: ".literal.lighterGray + (anim.id?.let { "\"$it\"" } ?: "")
                }

                text += "\t...\n".literal.gray
                text += "}".literal
                bitmapFile += TextViewWidget.Line(header, text)
            }
        }
        files["bitmap"] = bitmapFile

        // Variants
        val assetsFile = mutableListOf<TextViewWidget.Line>()
        for ((name, variant) in bot.assets.variants) {
            var text = Component.empty()
            variant.model?.let { text += "model = ".literal + it + "\n" }
            variant.texture?.let { text += "texture = ".literal + it + "\n" }
            assetsFile += TextViewWidget.Line(name.literal, text)
        }
        files["assets"] = assetsFile

        // Model info
        val model = ShowbizClient.botModels[bot.getDefaultModel()]
        val modelFile = mutableListOf<TextViewWidget.Line>()
        model?.forEach { (name, model) ->
            val model = model.bakedModel
            var text = Component.empty()
            text += "id: ".literal.lighterGray + model.properties.identifier.orEmpty() + "\n"
            text += "bounds: ".literal.lighterGray + model.properties.visibleBoundsOffset.joinToString() + "\n"
            text += "texture: ".literal.lighterGray + "${model.properties.textureWidth.toInt()}x${model.properties.textureHeight.toInt()}" + "\n"
            text += "bones: ".literal.lighterGray + model.topLevelBones.joinToString { it.name } + "\n"
            modelFile += TextViewWidget.Line(name.literal, text)
        }
        files["models"] = modelFile

        // Physics
        val physicsFile = mutableListOf<TextViewWidget.Line>()
        physicsFile += TextViewWidget.Line(
            "Nuh uh".literal,
            ("This entire screen is hard-coded because I can't be bothered to automatically cache and load all the files, " +
                    "and it's an absolute PAIN to add all of these tabs right now, so uhh... Coming in a next update or something - Floof").literal
        )
        files["physics"] = physicsFile

        // Adding content
        for ((id, lines) in files) {
            viewWidget.addTab(id.literal, badge = null, lines = lines)
        }
        viewWidget.refresh()

        // Close button
        addRenderableWidget(
            Button.builder(CommonComponents.GUI_BACK) { onClose() }
                .bounds(width / 2 - 100, height - 25, 200, 20)
                .build()
        )
    }

    override fun onClose() {
        if (parent != null) minecraft?.setScreen(parent)
        else super.onClose()
    }
    
    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.render(guiGraphics, mouseX, mouseY, partialTick)
        guiGraphics.drawCenteredString(font, title, width / 2, 12, CommonColors.WHITE)
    }
}