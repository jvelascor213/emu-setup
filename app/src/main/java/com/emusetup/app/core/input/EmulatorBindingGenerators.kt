package com.emusetup.app.core.input

import com.emusetup.app.core.config.IniDocument
import com.emusetup.app.core.config.QtIniSerializer
import com.emusetup.app.core.config.RetroArchCfgDocument

/**
 * Generadores de bindings por emulador a partir de perfiles reales detectados por InputManager (RF-10).
 * Soporta 1 o 2 mandos según el emulador (Eden, Cemu y RetroArch soportan P1 + P2; Azahar es 3DS P1).
 */
object EmulatorBindingGenerators {

    /**
     * Azahar (`config.ini` sección `[Controls]`):
     * Corrige además PA-06 (ZR usa `axis:22` cuando hay eje analógico GAS, C-Stick arriba/abajo usa `axis:14`).
     */
    fun applyAzaharBindings(doc: IniDocument, player1: ControllerProfile): IniDocument {
        val a = player1.axes
        doc.set("Controls", "button_a", "engine:gamepad,code:96")
        doc.set("Controls", "button_b", "engine:gamepad,code:97")
        doc.set("Controls", "button_x", "engine:gamepad,code:99")
        doc.set("Controls", "button_y", "engine:gamepad,code:100")
        doc.set("Controls", "button_l", "engine:gamepad,code:102")
        doc.set("Controls", "button_r", "engine:gamepad,code:103")
        doc.set("Controls", "button_start", "engine:gamepad,code:108")
        doc.set("Controls", "button_select", "engine:gamepad,code:109")
        doc.set("Controls", "button_zl", a.leftTriggerAxis?.let { "engine:gamepad,axis:$it,threshold:0.5,direction:1" } ?: "engine:gamepad,code:104")
        doc.set("Controls", "button_zr", a.rightTriggerAxis?.let { "engine:gamepad,axis:$it,threshold:0.5,direction:1" } ?: "engine:gamepad,code:105")
        doc.set("Controls", "dpad_up", "engine:gamepad,code:19")
        doc.set("Controls", "dpad_down", "engine:gamepad,code:20")
        doc.set("Controls", "dpad_left", "engine:gamepad,code:21")
        doc.set("Controls", "dpad_right", "engine:gamepad,code:22")
        doc.set("Controls", "circlepad_up", "engine:gamepad,axis:${a.leftY},threshold:0.5,direction:-1")
        doc.set("Controls", "circlepad_down", "engine:gamepad,axis:${a.leftY},threshold:0.5,direction:1")
        doc.set("Controls", "circlepad_left", "engine:gamepad,axis:${a.leftX},threshold:0.5,direction:-1")
        doc.set("Controls", "circlepad_right", "engine:gamepad,axis:${a.leftX},threshold:0.5,direction:1")
        doc.set("Controls", "cstick_up", "engine:gamepad,axis:${a.rightY},threshold:0.5,direction:-1")
        doc.set("Controls", "cstick_down", "engine:gamepad,axis:${a.rightY},threshold:0.5,direction:1")
        doc.set("Controls", "cstick_left", "engine:gamepad,axis:${a.rightX},threshold:0.5,direction:-1")
        doc.set("Controls", "cstick_right", "engine:gamepad,axis:${a.rightX},threshold:0.5,direction:1")
        return doc
    }

    /**
     * Eden (`config.ini` sección `[Controls]` en formato Qt-INI):
     * Escribe `player_0_*` y `player_8_*` (handheld) para P1; si existe P2, activa `player_1_connected=true` y mapea `player_1_*`.
     */
    fun applyEdenBindings(
        doc: IniDocument,
        player1: ControllerProfile,
        player2: ControllerProfile? = null
    ): IniDocument {
        writeEdenPlayer(doc, playerIdx = 0, port = 0, ctrl = player1, connected = true)
        writeEdenPlayer(doc, playerIdx = 8, port = 0, ctrl = player1, connected = false)
        if (player2 != null) {
            writeEdenPlayer(doc, playerIdx = 1, port = 1, ctrl = player2, connected = true)
        } else {
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "player_1_connected", "false", isDefault = true)
        }
        return doc
    }

    private fun writeEdenPlayer(
        doc: IniDocument,
        playerIdx: Int,
        port: Int,
        ctrl: ControllerProfile,
        connected: Boolean
    ) {
        val display = "${ctrl.name} $port"
        val guid = ctrl.edenGuid
        val a = ctrl.axes
        val p = "player_$playerIdx"

        if (playerIdx != 8) {
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_connected", connected.toString(), isDefault = false)
        }

        fun btn(keyCode: Int) = "\"button:$keyCode,display:$display,guid:$guid,port:$port,engine:android\""

        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_a", btn(96))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_b", btn(97))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_x", btn(99))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_y", btn(100))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_lstick", btn(106))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_rstick", btn(107))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_l", btn(102))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_r", btn(103))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_zl", btn(104))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_zr", btn(105))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_plus", btn(108))
        QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_minus", btn(109))

        val hatX = a.hatX
        val hatY = a.hatY
        if (hatX != null && hatY != null) {
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_dleft", "\"invert:-,axis:$hatX,threshold:0.5,guid:$guid,port:$port,engine:android,display:$display\"")
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_dup", "\"invert:-,axis:$hatY,threshold:0.5,guid:$guid,port:$port,engine:android,display:$display\"")
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_dright", "\"invert:+,axis:$hatX,threshold:0.5,guid:$guid,port:$port,engine:android,display:$display\"")
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_ddown", "\"invert:+,axis:$hatY,threshold:0.5,guid:$guid,port:$port,engine:android,display:$display\"")
        } else {
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_dleft", btn(21))
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_dup", btn(19))
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_dright", btn(22))
            QtIniSerializer.setWithDefaultFlag(doc, "Controls", "${p}_button_ddown", btn(20))
        }

        QtIniSerializer.setWithDefaultFlag(
            doc, "Controls", "${p}_lstick",
            "\"invert_y:-,invert_x:+,offset_y:0,offset_x:0,engine:android,axis_y:${a.leftY},axis_x:${a.leftX},guid:$guid,port:$port,display:$display\""
        )
        QtIniSerializer.setWithDefaultFlag(
            doc, "Controls", "${p}_rstick",
            "\"invert_y:-,invert_x:+,offset_y:0,offset_x:0,engine:android,axis_y:${a.rightY},axis_x:${a.rightX},guid:$guid,port:$port,display:$display\""
        )
    }

    /**
     * Cemu (`controller0.xml` = Wii U GamePad, `controller1.xml` = Wii U Pro Controller para P2).
     */
    fun generateCemuControllerXml(
        ctrl: ControllerProfile,
        emulatedType: String = "Wii U GamePad"
    ): String {
        val safeName = ctrl.name
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val safeUuid = ctrl.descriptor.ifBlank { ctrl.edenGuid }
        val entries = listOf(
            27 to 4, 24 to 40, 23 to 46, 22 to 41, 21 to 47,
            16 to 107, 20 to 38, 19 to 44, 18 to 39, 17 to 45,
            15 to 106, 14 to 37, 13 to 36, 12 to 35, 11 to 34,
            10 to 109, 9 to 108, 8 to 105, 7 to 104, 6 to 103,
            5 to 102, 4 to 100, 3 to 99, 2 to 97, 1 to 96
        )
        return buildString {
            appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
            appendLine("<emulated_controller>")
            appendLine("\t<type>$emulatedType</type>")
            if (emulatedType == "Wii U GamePad") {
                appendLine("\t<toggle_display>0</toggle_display>")
            }
            appendLine("\t<controller>")
            appendLine("\t\t<api>Android</api>")
            appendLine("\t\t<uuid>$safeUuid</uuid>")
            appendLine("\t\t<display_name>$safeName</display_name>")
            appendLine("\t\t<axis>\n\t\t\t<deadzone>0.25</deadzone>\n\t\t\t<range>1</range>\n\t\t</axis>")
            appendLine("\t\t<rotation>\n\t\t\t<deadzone>0.25</deadzone>\n\t\t\t<range>1</range>\n\t\t</rotation>")
            appendLine("\t\t<trigger>\n\t\t\t<deadzone>0.25</deadzone>\n\t\t\t<range>1</range>\n\t\t</trigger>")
            appendLine("\t\t<mappings>")
            for ((mapping, button) in entries) {
                appendLine("\t\t\t<entry>")
                appendLine("\t\t\t\t<mapping>$mapping</mapping>")
                appendLine("\t\t\t\t<button>$button</button>")
                appendLine("\t\t\t</entry>")
            }
            appendLine("\t\t</mappings>")
            appendLine("\t</controller>")
            append("</emulated_controller>")
        }
    }

    /**
     * RetroArch (`retroarch.cfg`): escribe `input_player1_*` (y `input_player2_*` si hay 2 mandos).
     */
    fun applyRetroArchBindings(
        doc: RetroArchCfgDocument,
        player1: ControllerProfile,
        player2: ControllerProfile? = null
    ): RetroArchCfgDocument {
        writeRetroArchPlayer(doc, playerNum = 1, joypadIndex = 0)
        if (player2 != null) {
            writeRetroArchPlayer(doc, playerNum = 2, joypadIndex = 1)
        }
        return doc
    }

    private fun writeRetroArchPlayer(doc: RetroArchCfgDocument, playerNum: Int, joypadIndex: Int) {
        val p = "input_player$playerNum"
        doc.set("${p}_joypad_index", joypadIndex.toString())
        doc.set("${p}_a_btn", "96")
        doc.set("${p}_b_btn", "97")
        doc.set("${p}_x_btn", "99")
        doc.set("${p}_y_btn", "100")
        doc.set("${p}_l_btn", "102")
        doc.set("${p}_r_btn", "103")
        doc.set("${p}_l2_btn", "104")
        doc.set("${p}_r2_btn", "105")
        doc.set("${p}_l3_btn", "106")
        doc.set("${p}_r3_btn", "107")
        doc.set("${p}_start_btn", "108")
        doc.set("${p}_select_btn", "109")
        doc.set("${p}_up_btn", "h0up")
        doc.set("${p}_down_btn", "h0down")
        doc.set("${p}_left_btn", "h0left")
        doc.set("${p}_right_btn", "h0right")
    }
}
