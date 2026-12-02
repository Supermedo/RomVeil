package com.glyph.launcher.util

import android.view.KeyEvent

/**
 * Translates physical controller input (D-Pad, gamepad buttons, TV remote, keyboard)
 * into semantic actions for the RomVeil UI.
 */
object InputHandler {

    enum class Action {
        NAVIGATE_UP,
        NAVIGATE_DOWN,
        NAVIGATE_LEFT,     // previous letter / page
        NAVIGATE_RIGHT,    // next letter / page
        CONFIRM,           // A button / Enter
        BACK,              // B button / Back
        MENU,              // Start / Menu button — settings
        OPTIONS,           // Y button — ROM options (rescrape, delete, etc.)
        SEARCH,            // X button — toggle search
        TRIGGER_LEFT,      // L1 / LB — previous platform
        TRIGGER_RIGHT,     // R1 / RB — next platform
        TOGGLE_FAVORITE,   // Select button
        CYCLE_SORT,        // L2 / LT — change sort order
        RANDOM,            // R2 / RT — jump to a random game
        NONE
    }

    private val DIRECTIONS = setOf(Action.NAVIGATE_UP, Action.NAVIGATE_DOWN, Action.NAVIGATE_LEFT, Action.NAVIGATE_RIGHT)

    /** Held directions auto-repeat (fast scrolling); held buttons should fire only once. */
    fun isRepeatable(action: Action): Boolean = action in DIRECTIONS

    /** Map a raw KeyEvent to an [Action]. Only KEY_DOWN events count, so nothing fires twice. */
    fun mapKeyEvent(event: KeyEvent): Action {
        if (event.action != KeyEvent.ACTION_DOWN) return Action.NONE
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> Action.NAVIGATE_UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Action.NAVIGATE_DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> Action.NAVIGATE_LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Action.NAVIGATE_RIGHT

            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> Action.CONFIRM

            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE -> Action.BACK

            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_MENU -> Action.MENU

            KeyEvent.KEYCODE_BUTTON_Y -> Action.OPTIONS
            KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_SEARCH -> Action.SEARCH
            KeyEvent.KEYCODE_BUTTON_SELECT -> Action.TOGGLE_FAVORITE

            KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_PAGE_UP -> Action.TRIGGER_LEFT
            KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_PAGE_DOWN -> Action.TRIGGER_RIGHT

            KeyEvent.KEYCODE_BUTTON_L2 -> Action.CYCLE_SORT
            KeyEvent.KEYCODE_BUTTON_R2 -> Action.RANDOM

            else -> Action.NONE
        }
    }
}
