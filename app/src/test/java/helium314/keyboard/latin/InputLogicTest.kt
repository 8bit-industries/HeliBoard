// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.os.Handler
import android.os.Message
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.*
import androidx.core.content.edit
import helium314.keyboard.ShadowInputMethodManager2
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.ShadowInputMethodService.Companion.composingEnd
import helium314.keyboard.ShadowInputMethodService.Companion.composingStart
import helium314.keyboard.ShadowInputMethodService.Companion.selectedText
import helium314.keyboard.ShadowInputMethodService.Companion.selectionEnd
import helium314.keyboard.ShadowInputMethodService.Companion.selectionStart
import helium314.keyboard.ShadowLocaleManagerCompat
import helium314.keyboard.event.Event
import helium314.keyboard.event.HapticEvent
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.KeyboardElement
import helium314.keyboard.keyboard.KeyboardId
import helium314.keyboard.keyboard.KeyboardLayoutSet
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.MainKeyboardView
import helium314.keyboard.keyboard.emoji.EmojiKeyNavigation
import helium314.keyboard.keyboard.emoji.FakeEmojiGrid
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.ShadowFacilitator2.Companion.lastAddedWord
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.common.LocaleUtils.constructLocale
import helium314.keyboard.latin.common.StringUtils
import helium314.keyboard.latin.inputlogic.InputLogic
import helium314.keyboard.latin.inputlogic.SpaceState
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsValues
import helium314.keyboard.latin.utils.RecapitalizeMode
import helium314.keyboard.latin.utils.ScriptUtils
import helium314.keyboard.latin.utils.SubtypeSettings
import helium314.keyboard.latin.utils.getTimestampFormatter
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLog
import org.robolectric.util.reflector.Direct
import org.robolectric.util.reflector.ForType
import org.robolectric.util.reflector.Reflector.reflector
import java.util.*
import kotlin.math.min
import kotlin.streams.asSequence
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [
    ShadowLocaleManagerCompat::class,
    ShadowInputMethodManager2::class,
    ShadowInputMethodService::class,
    ShadowKeyboardSwitcher::class,
    ShadowHandler::class,
    ShadowFacilitator2::class,
])
class InputLogicTest {
    private val latinIME = Robolectric.setupService(LatinIME::class.java)
    private val settingsValues get() = Settings.getValues()
    private val inputLogic get() = latinIME.mInputLogic
    private val connection: RichInputConnection get() = inputLogic.mConnection
    private val composerReader = InputLogic::class.java.getDeclaredField("mWordComposer").apply { isAccessible = true }
    private val composer get() = composerReader.get(inputLogic) as WordComposer
    private val spaceStateReader = InputLogic::class.java.getDeclaredField("mSpaceState").apply { isAccessible = true }
    private val spaceState get() = spaceStateReader.get(inputLogic) as Int
    private val beforeComposingReader = RichInputConnection::class.java.getDeclaredField("mCommittedTextBeforeComposingText").apply { isAccessible = true }
    private val connectionTextBeforeComposingText get() = (beforeComposingReader.get(connection) as CharSequence).toString()
    private val composingReader = RichInputConnection::class.java.getDeclaredField("mComposingText").apply { isAccessible = true }
    private val connectionComposingText get() = (composingReader.get(connection) as CharSequence).toString()

    private val textBeforeCursor get() = ShadowInputMethodService.textBeforeCursor
    private val textAfterCursor get() = ShadowInputMethodService.textAfterCursor
    private val composingText get() = ShadowInputMethodService.composingText
    private val text get() = ShadowInputMethodService.text
    private val cursor get() = ShadowInputMethodService.cursor
    private var currentInputType get() = ShadowInputMethodService.currentInputType
        set(value) { ShadowInputMethodService.currentInputType = value }

    init {
        ShadowLog.setupLogging()
        ShadowLog.stream = System.out
    }

    @Test fun inputCode() {
        input('c')
        assertEquals("c", textBeforeCursor)
        assertEquals("c", getTextFromConnection())
        assertEquals("", textAfterCursor)
        assertEquals("c", composingText)
        latinIME.mHandler.onFinishInput()
        assertEquals("", composingText)
    }

    @Test fun hardwareKeyRequestsOneSuggestionStripUpdate() {
        assertEquals(true, hardwareKeyPress(KeyEvent.KEYCODE_C))
        assertEquals("c", composingText)
        assertEquals(1, delayedMessages.count { it.what == LatinIME.UIHandler.MSG_UPDATE_SUGGESTION_STRIP })
        handleMessages()
    }

    @Test fun hardwareKeyDoesNotReachSoftwareKeyboardLayoutState() {
        hardwareKeyPress(KeyEvent.KEYCODE_C)
        handleMessages()
        assertEquals("c", composingText)
        assertEquals(0, keyboardSwitcherEvents.size)
    }

    // Shift and the locks only choose the character: the letter must join the composing word, and an emoji entered
    // next must go after it, not in front of it
    @Test fun hardwareLetterWithShiftOrLockJoinsComposingWord() {
        listOf(SHIFT to "X", KeyEvent.META_NUM_LOCK_ON to "x").forEach { (metaState, letter) ->
            setText("hello ")
            chainInput("world")
            assertEquals(true, hardwareKeyPress(KeyEvent.KEYCODE_X, metaState))
            handleMessages()
            assertEquals("hello world$letter", text, "meta state $metaState")
            assertEquals("world$letter", composingText, "meta state $metaState")
            input(0x1F600)
            assertEquals("hello world$letter😀", text, "meta state $metaState")
        }
    }

    @Test fun hardwareKeyUpdatesShiftState() {
        setText("hello")
        shiftStateUpdates = 0
        hardwareKeyPress(KeyEvent.KEYCODE_DEL)
        assertEquals("hell", text)
        assertEquals(1, shiftStateUpdates) // delete requires an immediate shift state update
        handleMessages()
    }

    // e.g. ctrl+space: such shortcuts are left to the system, and must not crash the keyboard (as dead key with invalid code point)
    @Test fun hardwareSpaceAndEnterWithoutCharacterAreNotHandled() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        setText("hello")
        listOf(
            KeyEvent.KEYCODE_SPACE to (KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON),
            KeyEvent.KEYCODE_ENTER to (KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON),
            KeyEvent.KEYCODE_SPACE to (KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON),
        ).forEach { (keyCode, metaState) ->
            assertEquals(false, latinIME.onKeyDown(keyCode, mockHardwareKeyWithoutCharacter(keyCode, metaState)))
            handleMessages()
            assertEquals("hello", text)
        }
    }

    @Test fun hardwareSpaceAndEnterWithCharacterAreHandled() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        ShadowInputMethodService.currentImeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION // enter inserts a new line
        setText("hello")
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE))
        assertEquals("hello ", text)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_ENTER))
        assertEquals("hello \n", text)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_ENTER, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON))
        assertEquals("hello \n\n", text)
    }

    @Test fun ctrlSpaceWithTwoLanguagesSwitchesLanguageAndConsumesPressAndRelease() {
        val (english, dutch) = enableEnglishAndDutch()
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(dutch, currentSubtype())
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE, CTRL))

        // Ctrl may be released before Space
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(english, currentSubtype())
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE))
        assertEquals("", text)
    }

    @Test fun shiftCtrlSpaceGoesBackward() {
        val (english, _) = enableEnglishAndDutch()
        val german = SubtypeSettings.getResourceSubtypesForLocale("de".constructLocale()).first()
        SubtypeSettings.addEnabledSubtype(latinIME.prefs(), german) // de, en-US, nl
        latinIME.switchToSubtype(english)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL or SHIFT))
        assertEquals(german, currentSubtype())
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE, CTRL or SHIFT))
    }

    @Test fun atTheEndOfTheListCtrlSpaceHandsOverToAnotherKeyboard() {
        val (english, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(keyboard("com.other.keyboard"))
        latinIME.switchToSubtype(dutch)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals("com.other.keyboard/.Ime", ShadowInputMethodService.switchedToInputMethod)
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE))
        // the system destroys this keyboard when the switch happens, the walk resumes at the other end
        latinIME.onDestroy()
        assertEquals(english, currentSubtype())
    }

    @Test fun atTheStartOfTheListShiftCtrlSpaceHandsOverToAnotherKeyboard() {
        val (_, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(keyboard("com.other.keyboard"))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL or SHIFT))
        assertEquals("com.other.keyboard/.Ime", ShadowInputMethodService.switchedToInputMethod)
        latinIME.onDestroy()
        assertEquals(dutch, currentSubtype())
    }

    @Test fun theHandOverSkipsAVoiceInputMethod() {
        val (_, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(voiceInput("com.voice"), keyboard("com.other.keyboard"))
        latinIME.switchToSubtype(dutch)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals("com.other.keyboard/.Ime", ShadowInputMethodService.switchedToInputMethod)
    }

    @Test fun withoutAnotherKeyboardCtrlSpaceWrapsAround() {
        val (english, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(voiceInput("com.voice"))
        latinIME.switchToSubtype(dutch)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(english, currentSubtype())
        assertEquals(null, ShadowInputMethodService.switchedToInputMethod)
    }

    // The system may drop the switch request without telling the keyboard. Then this keyboard stays, and its
    // language must not have changed.
    @Test fun aHandOverThatDoesNotHappenIsForgottenOnTouchInput() {
        val (_, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(keyboard("com.other.keyboard"))
        latinIME.switchToSubtype(dutch)
        hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL)
        hardwareKeyUp(KeyEvent.KEYCODE_SPACE)
        latinIME.mKeyboardActionListener.onPressKey('a'.code, 0, 1, HapticEvent.KEY_PRESS)
        latinIME.onDestroy()
        assertEquals(dutch, currentSubtype())
    }

    @Test fun withALanguageThatIsNotEnabledCtrlSpaceStartsTheWalk() {
        val (english, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(keyboard("com.other.keyboard"))
        latinIME.switchToSubtype(SubtypeSettings.getResourceSubtypesForLocale("de".constructLocale()).first())
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL or SHIFT))
        assertEquals(dutch, currentSubtype())
        latinIME.switchToSubtype(SubtypeSettings.getResourceSubtypesForLocale("de".constructLocale()).first())
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(english, currentSubtype())
        assertEquals(null, ShadowInputMethodService.switchedToInputMethod)
    }

    // e.g. the release went to another window
    @Test fun aLostReleaseOfCtrlSpaceDoesNotSwallowALaterSpaceRelease() {
        enableEnglishAndDutch()
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(false, latinIME.onKeyDown(KeyEvent.KEYCODE_SPACE, mockHardwareKeyWithoutCharacter(KeyEvent.KEYCODE_SPACE, 0)))
        assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_SPACE))
    }

    @Test fun aHandOverThatDoesNotHappenDoesNotChangeTheLanguage() {
        val (_, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(keyboard("com.other.keyboard"))
        latinIME.switchToSubtype(dutch)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE))
        assertEquals(dutch, currentSubtype())
        // still here and typing: the hand-over did not happen, leaving later in another way keeps the language
        hardwareKeyDown(KeyEvent.KEYCODE_A)
        latinIME.onDestroy()
        assertEquals(dutch, currentSubtype())
    }

    @Test fun withTheShortcutSwitchedOffCtrlSpaceIsLeftToTheSystem() {
        val (english, _) = enableEnglishAndDutch()
        latinIME.prefs().edit { putBoolean(Settings.PREF_HARDWARE_LANGUAGE_SWITCH, false) }
        assertEquals(false, latinIME.onKeyDown(KeyEvent.KEYCODE_SPACE, mockHardwareKeyWithoutCharacter(KeyEvent.KEYCODE_SPACE, CTRL)))
        handleMessages()
        assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(english, currentSubtype())
    }

    @Test fun holdingCtrlSpaceSwitchesOnlyOnce() {
        val (_, dutch) = enableEnglishAndDutch()
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL, repeatCount = 1))
        assertEquals(dutch, currentSubtype())
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals("", text)
    }

    @Test fun releasingCtrlWhileHoldingSpaceKeepsThePressConsumed() {
        val (_, dutch) = enableEnglishAndDutch()
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, repeatCount = 1))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE))
        assertEquals(dutch, currentSubtype())
        assertEquals("", text)
    }

    // an input method without subtypes has one implicit subtype, Android counts it as a keyboard
    @Test fun theHandOverTakesAKeyboardWithoutSubtypes() {
        val (_, dutch) = enableEnglishAndDutch()
        enableOtherInputMethods(voiceInput("com.voice"), inputMethod("com.other.keyboard", auxiliary = null))
        latinIME.switchToSubtype(dutch)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals("com.other.keyboard/.Ime", ShadowInputMethodService.switchedToInputMethod)
    }

    @Test fun ctrlSpaceWithOneLanguageIsLeftToTheSystem() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        val before = currentSubtype()
        assertEquals(1, SubtypeSettings.getEnabledSubtypes(true).size)
        assertEquals(false, latinIME.onKeyDown(KeyEvent.KEYCODE_SPACE, mockHardwareKeyWithoutCharacter(KeyEvent.KEYCODE_SPACE, CTRL)))
        handleMessages()
        assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(before, currentSubtype())
        assertEquals(null, ShadowInputMethodService.switchedToInputMethod)
    }

    // ------- emoji view and hardware keys ---------

    @Test fun withTheEmojiViewShowingArrowsAndEnterAreTakenOnPressAndRelease() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        setText("hello")
        emojiGrid.shown = true
        listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_ENTER).forEach {
            assertEquals(true, hardwareKeyDown(it), "press of ${KeyEvent.keyCodeToString(it)}")
            assertEquals(true, hardwareKeyUp(it), "release of ${KeyEvent.keyCodeToString(it)}")
        }
        assertEquals(0, emojiGrid.selected)
        assertEquals(listOf(0), emojiGrid.entered)
        assertEquals("hello", text)
        assertEquals(5, cursor)
    }

    @Test fun withTheEmojiViewHiddenArrowsAndEnterActOnTheTextAsBefore() {
        val keys = listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_UP)
        fun typeKeys(): List<Any> {
            setText("hello")
            val handled = keys.map { hardwareKeyDown(it) to hardwareKeyUp(it) }
            return listOf(handled, text, cursor)
        }
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        ShadowInputMethodService.currentImeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION // enter inserts a new line
        emojiKeyNavigation = null // as before this feature
        val before = typeKeys()
        emojiKeyNavigation = EmojiKeyNavigation(emojiGrid)
        emojiGrid.shown = false
        assertEquals(before, typeKeys())
        assertEquals(-1, emojiGrid.selected)
    }

    @Test fun withoutHardwareKeyboardSupportTheEmojiViewTakesNothing() {
        setText("hello")
        emojiGrid.shown = true
        listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ESCAPE).forEach {
            assertEquals(false, hardwareKeyDown(it))
            assertEquals(false, hardwareKeyUp(it))
        }
        assertEquals(-1, emojiGrid.selected)
    }

    @Test fun lettersTypeWhileTheEmojiViewIsShowing() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        emojiGrid.shown = true
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_A))
        assertEquals("a", text)
    }

    // the Clicks Power Keyboard sends this chord for its emoji key
    @Test fun theAltKChordTogglesTheEmojiViewOnceAndIsTaken() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        setText("hello")
        pressEmojiChord()
        assertEquals(listOf(KeyboardSwitcher.KeyboardSwitchState.EMOJI), toggles)
        assertEquals(true, emojiGrid.shown)
        assertEquals("hello", text)

        // Alt may be released before K
        assertEquals(false, hardwareKeyDown(KeyEvent.KEYCODE_ALT_LEFT, ALT))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_K, ALT))
        assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_ALT_LEFT))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_K))
        assertEquals(2, toggles.size)
        assertEquals(false, emojiGrid.shown)
        assertEquals("hello", text)
    }

    @Test fun aHeldAltKChordTogglesTheEmojiViewOnce() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        hardwareKeyDown(KeyEvent.KEYCODE_ALT_LEFT, ALT)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_K, ALT))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_K, ALT, repeatCount = 1))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_K, ALT))
        hardwareKeyUp(KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals(1, toggles.size)
        assertEquals("", text)
    }

    @Test fun theAltKChordIsTakenWithCapsLockOrNumLockOn() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        listOf(KeyEvent.META_CAPS_LOCK_ON, KeyEvent.META_NUM_LOCK_ON, KeyEvent.META_SCROLL_LOCK_ON).forEach { lock ->
            assertEquals(false, hardwareKeyDown(KeyEvent.KEYCODE_ALT_LEFT, ALT or lock))
            assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_K, ALT or lock), "press with $lock")
            assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_K, lock), "release with $lock")
            assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_ALT_LEFT, lock))
        }
        assertEquals(3, toggles.size)
        assertEquals("", text)
    }

    // e.g. the release went to another window
    @Test fun aLostReleaseOfTheChordDoesNotSwallowALaterRelease() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        hardwareKeyDown(KeyEvent.KEYCODE_ALT_LEFT, ALT)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_K, ALT))
        hardwareKeyUp(KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_K))
        assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_K))
        assertEquals("k", text)
    }

    @Test fun altAloneStillTogglesTheEmojiView() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        hardwareKeyDown(KeyEvent.KEYCODE_ALT_LEFT, ALT)
        hardwareKeyUp(KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals(listOf(KeyboardSwitcher.KeyboardSwitchState.EMOJI), toggles)
    }

    @Test fun withEmojiForPhysicalKeyboardOffTheChordIsNotTaken() {
        latinIME.prefs().edit {
            putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true)
            putBoolean(Settings.PREF_ENABLE_EMOJI_ALT_PHYSICAL_KEY, false)
        }
        hardwareKeyDown(KeyEvent.KEYCODE_ALT_LEFT, ALT)
        hardwareKeyDown(KeyEvent.KEYCODE_K, ALT)
        assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_K))
        hardwareKeyUp(KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals(emptyList(), toggles)
    }

    // ------- inline emoji search results and hardware keys ---------

    @Test fun withInlineEmojiResultsDownSelectsLeftAndRightMoveAndEnterEntersAllTakenOnPressAndRelease() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        setText("hi :shrug")
        stripEmoji.shown = true
        assertTakenOnPressAndRelease(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_ENTER)
        assertEquals(listOf(1), stripEmoji.entered)
        assertEquals("hi :shrug", text)
    }

    @Test fun enterReplacesTheInlineEmojiSearchWithTheSelectedEmojiAsATapDoes() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        setText("hi :shrug")
        startInlineEmojiSearch(listOf("🤷", "🙆", "🙅"))
        assertTakenOnPressAndRelease(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_ENTER)
        assertEquals("hi 🙆", text)
    }

    @Test fun aHeldEnterOpensTheVariantsAndEnterReplacesTheSearchWithOne() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        setText("hi :shrug")
        startInlineEmojiSearch(listOf("🤷", "🙆", "🙅"), variants = mapOf(1 to listOf("🙆🏻", "🙆🏼", "🙆🏽", "🙆🏾", "🙆🏿")))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT))
        // held: the key repeats until the variants open
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_ENTER))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_ENTER, repeatCount = 1))
        stripEmoji.passLongPressTimeout()
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_ENTER, repeatCount = 2))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_ENTER))
        assertEquals(true, stripEmoji.variantsShowing)
        assertEquals("hi :shrug", text)

        assertTakenOnPressAndRelease(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_ENTER)
        assertEquals("hi 🙆🏽", text)
    }

    @Test fun withInlineEmojiResultsButNoSelectionArrowsAndEnterActOnTheTextAsBefore() {
        val keys = listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_ESCAPE)
        fun typeKeys(): List<Any> {
            setText("hi :shrug")
            val handled = keys.map { hardwareKeyDown(it) to hardwareKeyUp(it) }
            return listOf(handled, text, cursor)
        }
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        ShadowInputMethodService.currentImeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION // enter inserts a new line
        stripKeyNavigation = null // as before this feature
        val before = typeKeys()
        stripKeyNavigation = EmojiKeyNavigation(stripEmoji, EmojiKeyNavigation.Surface.SUGGESTION_STRIP)
        stripEmoji.shown = true
        assertEquals(before, typeKeys())
        assertEquals(-1, stripEmoji.selected)
        assertEquals(emptyList(), stripEmoji.entered)
    }

    @Test fun withoutHardwareKeyboardSupportTheInlineEmojiResultsTakeNothing() {
        setText("hi :shrug")
        stripEmoji.shown = true
        listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_ESCAPE).forEach {
            assertEquals(false, hardwareKeyDown(it), "press of ${KeyEvent.keyCodeToString(it)}")
            assertEquals(false, hardwareKeyUp(it), "release of ${KeyEvent.keyCodeToString(it)}")
        }
        assertEquals(-1, stripEmoji.selected)
        assertEquals(emptyList(), stripEmoji.entered)
    }

    /**
     * Four subjects add checks to the same hardware key handling: the language switch, the emoji view, the inline
     * emoji search results and the suggestion updates. The order of the checks decides which one gets a key, and a
     * merge does not report it.
     */
    @Test fun hardwareKeyHandlingOrder() {
        val (english, dutch) = enableEnglishAndDutch()
        emojiGrid.shown = true

        // with the emoji view open, Ctrl+Space still switches the language, and arrows still move the selection
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(dutch, currentSubtype())
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(1, emojiGrid.selected)
        // and a plain letter types and asks for one suggestion bar update
        assertEquals(true, latinIME.onKeyDown(KeyEvent.KEYCODE_A, KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A, 0, 0)))
        assertEquals(1, delayedMessages.count { it.what == LatinIME.UIHandler.MSG_UPDATE_SUGGESTION_STRIP })
        handleMessages()
        assertEquals("a", text)

        // the emoji opening chord closes the view, once
        pressEmojiChord()
        assertEquals(listOf(KeyboardSwitcher.KeyboardSwitchState.EMOJI), toggles)
        assertEquals(false, emojiGrid.shown)
        assertEquals("a", text)

        // with the view closed too
        assertEquals(true, latinIME.onKeyDown(KeyEvent.KEYCODE_B, KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_B, 0, 0)))
        assertEquals(1, delayedMessages.count { it.what == LatinIME.UIHandler.MSG_UPDATE_SUGGESTION_STRIP })
        handleMessages()
        assertEquals("ab", text)

        // with inline emoji search results showing, Ctrl+Space still switches the language
        stripEmoji.shown = true
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_SPACE, CTRL))
        assertEquals(english, currentSubtype())
        // the emoji view comes first, while it is open it takes the arrows
        emojiGrid.shown = true
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(-1, stripEmoji.selected)
        emojiGrid.shown = false
        // then Down selects the first result
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(0, stripEmoji.selected)
        // and a plain letter drops the selection, types and asks for one suggestion bar update
        assertEquals(true, latinIME.onKeyDown(KeyEvent.KEYCODE_C, KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_C, 0, 0)))
        assertEquals(1, delayedMessages.count { it.what == LatinIME.UIHandler.MSG_UPDATE_SUGGESTION_STRIP })
        handleMessages()
        assertEquals(-1, stripEmoji.selected)
        assertEquals("abc", text)
        stripEmoji.shown = false

        // the emoji hotkeys come before the "Hardware keyboard support" check, as on v4.2
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, false) }
        pressEmojiChord()
        assertEquals(2, toggles.size)
        assertEquals("abc", text)
    }

    @Test fun delete() {
        setText("hello there ")
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello there", text)
        assertEquals("there", composingText)
    }

    @Test fun deleteMultiCodepointText() {
        setText("hello there \uD83E\uDF00")
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello there ", text)
    }

    @Test fun deleteCombinedText() {
        setText("hello there э́")
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello there ", text)

        setText("hello there H̵̛͕̞̦̰̜͍̰̥̟͆̏͂̌͑́ͅ")
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello there ", text)
    }

    @Test fun deleteInsideWord() {
        setText("hello you there")
        setCursorPosition(8) // after o in you
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello yu there", text)
        assertEquals("yu", composingText)
    }

    @Test fun insertLetterIntoWord() {
        setText("hello")
        setCursorPosition(3) // after first l
        input('i')
        assertEquals("helilo", getWordAtCursor())
        assertEquals("helilo", getTextFromConnection())
        assertEquals(4, getCursorPosition())
        assertEquals(4, cursor)
        assertEquals("", composingText)
    }

    @Test fun insertLetterIntoWordWithWeirdEditor() {
        currentInputType = 180225 // should not change much, but just to be sure
        setText("hello")
        setCursorPosition(3, weirdTextField = true) // after first l
        input('i')
        assertEquals("helilo", getWordAtCursor())
        assertEquals("helilo", getTextFromConnection())
        assertEquals(4, getCursorPosition())
        assertEquals(4, cursor)
    }

    @Test fun insertLetterIntoOneOfSeveralWords() {
        setText("hello my friend")
        setCursorPosition(7) // between m and y
        input('a')
        assertEquals("may", getWordAtCursor())
        assertEquals("hello may friend", getTextFromConnection())
        assertEquals(8, getCursorPosition())
        assertEquals(8, cursor)
    }

    @Test fun combineHangul() {
        val ko = SubtypeSettings.getResourceSubtypesForLocale("ko".constructLocale()).first()
        latinIME.switchToSubtype(ko)
        chainInput("ㅂㄱㅑ")
        assertEquals("ㅂ갸", text)
    }

    @Test fun emojiHangul() {
        val ko = SubtypeSettings.getResourceSubtypesForLocale("ko".constructLocale()).first()
        latinIME.switchToSubtype(ko)
        input(0x1F970)
        assertEquals("\uD83E\uDD70", text)
    }

    // todo: make it work, but it might not be that simple because adding is done in combiner
    //  https://github.com/HeliBorg/HeliBoard/issues/214
    @Test fun insertLetterIntoWordHangulFails() {
        if (BuildConfig.BUILD_TYPE == "runTests") return
        latinIME.switchToSubtype(SubtypeSettings.getResourceSubtypesForLocale("ko".constructLocale()).first())
        chainInput("ㅛㅎㄹㅎㅕㅛ")
        setCursorPosition(3)
        input('ㄲ') // fails, as expected from the hangul issue when processing the event in onCodeInput
        assertEquals("ㅛㅎㄹㄲ혀ㅛ", getWordAtCursor())
        assertEquals("ㅛㅎㄹㄲ혀ㅛ", getTextFromConnection())
        assertEquals("ㅛㅎㄹㄲ혀ㅛ", textBeforeCursor + textAfterCursor)
        assertEquals(4, getCursorPosition())
        assertEquals(4, cursor)
    }

    // see issue 1447
    @Test fun separatorAfterHangul() {
        latinIME.switchToSubtype(SubtypeSettings.getResourceSubtypesForLocale("ko".constructLocale()).first())
        chainInput("ㅛ.")
        assertEquals("ㅛ.", text)
    }

    @Test fun deleteHangulInDebugMode() { // issue 1551, later only happened on phone
        latinIME.switchToSubtype(SubtypeSettings.getResourceSubtypesForLocale("ko".constructLocale()).first())
        setText("ㅛㅛ ")
        functionalKeyPress(KeyCode.DELETE)
        functionalKeyPress(KeyCode.DELETE)
        functionalKeyPress(KeyCode.DELETE)
    }

    @Test fun separatorUnselectsWord() {
        setText("hello")
        assertEquals("hello", composingText)
        input('.')
        assertEquals("", composingText)
    }

    @Test fun autospace() {
        setText("hello")
        input('.')
        input('a')
        assertEquals("hello.a", textBeforeCursor)
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        setText("hello")
        input('.')
        input('a')
        assertEquals("hello. a", textBeforeCursor)
    }

    @Test fun autospaceButWithTextAfter() {
        setText("hello there")
        setCursorPosition(5) // after hello
        input('.')
        input('a')
        assertEquals("hello.a", textBeforeCursor)
        assertEquals("hello.a there", text)
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        setText("hello there")
        setCursorPosition(5) // after hello
        input('.')
        input('a')
        assertEquals("hello. a", textBeforeCursor)
        assertEquals("hello. a there", text)
    }

    @Test fun noAutospaceInUrlField() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("example.net")
        assertEquals("example. net", text)
        lastAddedWord = ""
        setText("")
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        chainInput("example.net")
        assertEquals("", lastAddedWord)
        assertEquals("example.net", text)
        assertEquals("example.net", composingText)
    }

    @Test fun noAutospaceInUrlFieldWhenPickingSuggestion() {
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        chainInput("exam")
        pickSuggestion("example")
        assertEquals("example", text)
        input('.')
        assertEquals("example.", text)
    }

    @Test fun noAutospaceForDetectedUrl() { // "light" version, should work without url detection
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("http://example.net")
        assertEquals("http://example.net", text)
        assertEquals("http", lastAddedWord)
        assertEquals("example.net", composingText)
    }

    @Test fun noAutospaceForDetectedEmail() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("mail@example.com")
        assertEquals("mail@example.com", text)
        assertEquals("mail@example", lastAddedWord) // todo: do we want this? not really nice, but don't want to be too aggressive with URL detection disabled
        assertEquals("com", composingText) // todo: maybe this should still see the whole address as a single word? or don't be too aggressive?
        setText("")
        lastAddedWord = ""
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("mail@example.com")
        assertEquals("", lastAddedWord)
        assertEquals("mail@example.com", composingText)
    }

    @Test fun urlDetectionThings() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("...h")
        assertEquals("...h", text)
        assertEquals("h", composingText)
        reset()
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("bla..")
        assertEquals("bla..", text)
        assertEquals("", composingText)
        reset()
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("bla.c")
        assertEquals("bla.c", text)
        assertEquals("bla.c", composingText)
        reset()
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        latinIME.prefs().edit { putBoolean(Settings.PREF_SHIFT_REMOVES_AUTOSPACE, true) }
        input("bla")
        input('.')
        functionalKeyPress(KeyCode.SHIFT) // should remove the phantom space (in addition to normal effect)
        input('c')
        assertEquals("bla.c", text)
        assertEquals("bla.c", composingText)
    }

    @Test fun stripSeparatorsBeforeAddingToHistoryWithURLDetection() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("example.com.")
        assertEquals("example.com.", composingText)
        input(' ')
        assertEquals("example.com", lastAddedWord)
    }

    @Test fun dontSelectConsecutiveSeparatorsWithURLDetection() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("bla..")
        assertEquals("", composingText)
        assertEquals("bla..", text)
    }

    @Test fun selectDoesSelect() {
        setText("this is some text")
        setCursorPosition(3, 8)
        assertEquals("s is ", text.substring(3, 8))
    }

    @Test fun noComposingForPasswordFields() {
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        input('a')
        input('b')
        assertEquals("", composingText)
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        input('.')
        input('c')
        assertEquals("", composingText)
    }

    @Test fun `don't select whole thing as composing word if URL detection disabled`() {
        setText("http://example.com")
        setCursorPosition(13) // between l and e
        assertEquals("example", composingText)
    }

    @Test fun `select whole thing except http(s) as composing word if URL detection enabled and selecting`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setText("http://example.com")
        setCursorPosition(13) // between l and e
        assertEquals("example.com", composingText)
        setText("http://bla.com http://example.com ")
        setCursorPosition(29) // between l and e
        assertEquals("example.com", composingText)
    }

    @Test fun `select whole thing except http(s) as composing word if URL detection enabled and typing`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("http://example.com")
        assertEquals("example.com", composingText)
    }

    @Test fun `don't add partial URL to history`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setText("http:/") // just so lastAddedWord isn't set to http
        chainInput("/bla.com")
        assertEquals("", lastAddedWord)
    }

    @Test fun urlProperlySelected() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        setText("http://example.com/here")
        setCursorPosition(18) // after .com
        functionalKeyPress(KeyCode.DELETE)
        functionalKeyPress(KeyCode.DELETE)
        functionalKeyPress(KeyCode.DELETE) // delete com
        // todo: do we really want no composing text?
        //  probably not... try not to break composing
        assertEquals("", composingText)
        chainInput("net")
        assertEquals("example.net", composingText)
    }

    @Test fun urlProperlySelectedWhenNotDeletingFullTld() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setText("http://example.com/here")
        setCursorPosition(18) // after .com
        functionalKeyPress(KeyCode.DELETE)
        functionalKeyPress(KeyCode.DELETE) // delete om
        // todo: this is a weird difference to deleting the full TLD (see urlProperlySelected)
        //  what do we want here? (probably consistency)
        assertEquals("example.c/here", composingText)
        chainInput("z")
        assertEquals("", composingText) // todo: this is a weird difference to deleting the full TLD
//        assertEquals("example.cz", composingText) // fails, but probably would be better than above
    }

    @Test fun dontCommitPartialUrlBeforeFirstPeriod() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        // type http://bla. -> bla not selected, but clearly url, also means http://bla is committed which we probably don't want
        chainInput("http://bla.")
        assertEquals("bla.", composingText)
    }

    @Test fun `intermediate commits in text field without protocol`() {
        chainInput("bla.")
        assertEquals("bla", lastAddedWord)
        chainInput("com/")
        assertEquals("com", lastAddedWord)
        chainInput("img.jpg")
        assertEquals("img", lastAddedWord)
        assertEquals("jpg", composingText)
    }

    @Test fun `intermediate commit in text field without protocol and with URL detection`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("bla.com/img.jpg")
        assertEquals("bla", lastAddedWord)
        assertEquals("bla.com/img.jpg", composingText)
    }

    @Test fun `only protocol commit in text field with protocol and URL detection`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("http://bla.com/img.jpg")
        assertEquals("http", lastAddedWord)
        assertEquals("bla.com/img.jpg", composingText)
    }

    @Test fun `no intermediate commit in URL field with protocol`() {
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        chainInput("http://bla.com/img.jpg")
        assertEquals("http", lastAddedWord) // todo: somehow avoid?
        assertEquals("http://bla.com/img.jpg", text)
        assertEquals("bla.com/img.jpg", composingText)
    }

    @Test fun `no intermediate commit in URL field with protocol and URL detection`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        chainInput("http://bla.com/img.jpg")
        assertEquals("http", lastAddedWord) // todo: somehow avoid?
        assertEquals("http://bla.com/img.jpg", text)
        assertEquals("bla.com/img.jpg", composingText)
    }

    @Test fun `no intermediate commit in URL field without protocol`() {
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        chainInput("bla.com/img.jpg")
        assertEquals("", lastAddedWord)
        assertEquals("bla.com/img.jpg", text)
        assertEquals("bla.com/img.jpg", composingText)
    }

    @Test fun `no intermediate commit in URL field without protocol and with URL detection`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        chainInput("bla.com/img.jpg")
        assertEquals("", lastAddedWord)
        assertEquals("bla.com/img.jpg", text)
        assertEquals("bla.com/img.jpg", composingText)
    }

    @Test fun `don't accidentally detect some other text fields as URI`() {
        // see comment in InputLogic.textBeforeCursorMayBeUrlOrSimilar
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE)
        chainInput("Hey,why")
        assertEquals("Hey, why", text)
    }

    @Test fun `URL detection does not trigger on non-words`() {
        // first make sure it works without URL detection
        chainInput("15:50-17")
        assertEquals("15:50-17", text)
        assertEquals("", composingText)
        // then with URL detection
        reset()
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        chainInput("15:50-17")
        assertEquals("15:50-17", text)
        assertEquals("", composingText)
    }

    @Test fun `autospace after selecting a suggestion`() {
        pickSuggestion("this")
        input('b')
        assertEquals("this b", text)
        assertEquals("b", composingText)
    }

    @Test fun `autospace works in URL field when input isn't URL`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        pickSuggestion("this")
        input('b')
        assertEquals("this b", text)
        assertEquals("b", composingText)
    }

    // https://github.com/HeliBorg/HeliBoard/issues/215
    // https://github.com/HeliBorg/HeliBoard/issues/229
    @Test fun `autospace works in URL field when input isn't URL, also for multiple suggestions`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        pickSuggestion("this")
        pickSuggestion("is")
        assertEquals("this is", text)
        pickSuggestion("not")
        assertEquals("this is not", text)
        input('c')
        assertEquals("this is not c", text)
        assertEquals("c", composingText)
    }

    @Test fun `emoji is added to dictionary`() {
        // check both text and codepoint input
        chainInput("hello ")
        input(0x1F36D)
        assertEquals(StringUtils.newSingleCodePointString(0x1F36D), lastAddedWord)
        reset()
        chainInput("hello ")
        input("🤗")
        assertEquals("\uD83E\uDD17", lastAddedWord)

        reset()
        chainInput("hello ")
        input("why 🤗 ") // not added because it's not only emoji (input can come from pasting)
        assertEquals("hello", lastAddedWord)
    }

    @Test fun `emoji uses phantom space`() {
        // check both text and codepoint input
        pickSuggestion("hi")
        input("🤗")
        assertEquals("\uD83E\uDD17", lastAddedWord)
        assertEquals("hi \uD83E\uDD17", text)
        reset()
        pickSuggestion("hi")
        input(0x1F36D)
        assertEquals(StringUtils.newSingleCodePointString(0x1F36D), lastAddedWord)
        assertEquals("hi ${StringUtils.newSingleCodePointString(0x1F36D)}", text)
    }

    // https://github.com/HeliBorg/HeliBoard/issues/230
    @Test fun `no autospace after opening quotes`() {
        chainInput("\"Hi\" \"h")
        assertEquals("\"Hi\" \"h", text)
        assertEquals("h", composingText)
        reset()
        chainInput("\"Hi\", \"h")
        assertEquals("\"Hi\", \"h", text)
        assertEquals("h", composingText)
    }

    @Test fun `autospace works in URL field when starting with quotes`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_URL_DETECTION, true) }
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        input("\"")
        pickSuggestion("this")
        input("i")
        assertEquals("\"this i", text)
    }

    @Test fun `double space results in period and space, and delete removes the period`() {
        chainInput("hello")
        input(' ')
        input(' ')
        assertEquals("hello. ", text)
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello ", text)
    }

    @Test fun `no weird space inside multi-"`() {
        chainInput("\"\"\"")
        assertEquals("\"\"\"", text)

        reset()
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("\"\"\"")
        assertEquals("\"\"\"", text)
    }

    @Test fun `autospace still happens after "`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("\"hello\"you")
        assertEquals("\"hello\" you", text)
    }

    @Test fun `autospace still happens after " if next word is in quotes`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("\"hello\"\"you\"")
        assertEquals("\"hello\" \"you\"", text)
    }

    @Test fun `autospace propagates over "`() {
        input('"')
        pickSuggestion("hello")
        assertEquals(spaceState, SpaceState.PHANTOM) // picking a suggestion sets phantom space state
        chainInput("\"you")
        assertEquals("\"hello\" you", text)
    }

    @Test fun `autospace still happens after " if nex word is in " and after comma`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("\"hello\",\"you\"")
        assertEquals("\"hello\", \"you\"", text)
    }

    @Test fun `autospace in json editor`() {
        latinIME.prefs().edit { putBoolean(Settings.PREF_AUTOSPACE_AFTER_PUNCTUATION, true) }
        chainInput("{\"label\":\"")
        assertEquals("{\"label\": \"", text)
        input('c')
        assertEquals("{\"label\": \"c", text)
    }

    @Test fun `text input and delete`() {
        input("hello")
        assertEquals("hello", text)
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hell", text)

        reset()
        input("hello ")
        assertEquals("hello ", text)
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello", text)
    }

    @Test fun `emoji text input and delete`() {
        input("🕵🏼")
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("", text)

        reset()
        input("\uD83D\uDD75\uD83C\uDFFC")
        input(' ')
        assertEquals("🕵🏼 ", text)
        functionalKeyPress(KeyCode.DELETE)
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("", text)
    }

    // emoRegex update to unicode 16.0 was required, https://github.com/HeliBorg/HeliBoard/issues/1760
    @Test fun `emojis deleted one by one`() {
        chainInput("\uD83E\uDEC6\uD83E\uDEC6\uD83E\uDEC6")
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("\uD83E\uDEC6\uD83E\uDEC6", text)
    }

    @Test fun `revert autocorrect on delete`() {
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
        chainInput("hullo")
        getAutocorrectedWithSpaceAfter("hello", "hullo")
        assertEquals("hello ", text)
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hullo", text)

        reset()
        setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
        latinIME.prefs().edit { putBoolean(Settings.PREF_BACKSPACE_REVERTS_AUTOCORRECT, false) }
        chainInput("hullo")
        getAutocorrectedWithSpaceAfter("hello", "hullo")
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("hello", text)
    }

    @Test fun `remove glide typing word on delete`() {
        glideTypingInput("hello")
        assertEquals("hello", text)
        functionalKeyPress(KeyCode.DELETE)
        assertEquals("", text)

        // todo: now we want some way to disable delete-all on backspace, either per setting or something else
        //  need to avoid getting into the mWordComposer.isBatchMode() part of handleBackspaceEvent
    }

    @Test fun timestamp() {
        chainInput("hello")
        functionalKeyPress(KeyCode.TIMESTAMP)
        assertEquals(Calendar.getInstance().time.time.toDouble(),
            getTimestampFormatter(latinIME).parse(text.substring(5))!!.time.toDouble(), 1000.0)
    }

    @Test fun inlineEmojiSearchStart() {
        assertEquals(true, InputLogic.isStartOfInlineEmojiSearch('t'.code, ':'.code, ' '.code, settingsValues))
        assertEquals(false, InputLogic.isStartOfInlineEmojiSearch(' '.code, ':'.code, ' '.code, settingsValues))
        assertEquals(true, InputLogic.isStartOfInlineEmojiSearch('t'.code, ':'.code, '.'.code, settingsValues))
        assertEquals(true, InputLogic.isStartOfInlineEmojiSearch('t'.code, ':'.code, "🌍".codePoints().asSequence().last(), settingsValues))
        assertEquals(false, InputLogic.isStartOfInlineEmojiSearch('t'.code, ':'.code, 't'.code, settingsValues))
        assertEquals(false, InputLogic.isStartOfInlineEmojiSearch('t'.code, ':'.code, '3'.code, settingsValues))
    }

    @Test fun inlineEmojiSearchString() {
        assertEquals("test", InputLogic.getInlineEmojiSearchString(":test"))
        assertEquals(null, InputLogic.getInlineEmojiSearchString("test"))
        assertEquals("test", InputLogic.getInlineEmojiSearchString(" :test"))
        assertEquals(null, InputLogic.getInlineEmojiSearchString("t:test"))
        assertEquals(null, InputLogic.getInlineEmojiSearchString("6:test"))
        assertEquals("test", InputLogic.getInlineEmojiSearchString("🌍:test"))
        assertEquals("test", InputLogic.getInlineEmojiSearchString(",:test"))
        assertEquals(null, InputLogic.getInlineEmojiSearchString(":test\nt"))
        assertEquals("/48", InputLogic.getInlineEmojiSearchString("2606:127.0.0.1::/48")) // do we want this?
    }

    @Test fun moveCursorHorizontally() {
        chainInput("hello")
        assertEquals(5, cursor)
        latinIME.mKeyboardActionListener.onHorizontalSpaceSwipe(-2)
        assertEquals(3, cursor)
        latinIME.mKeyboardActionListener.onHorizontalSpaceSwipe(-5)
        assertEquals(0, cursor)
        latinIME.mKeyboardActionListener.onHorizontalSpaceSwipe(-1)
        assertEquals(0, cursor)
        latinIME.mKeyboardActionListener.onHorizontalSpaceSwipe(3)
        assertEquals(3, cursor)
        latinIME.mKeyboardActionListener.onHorizontalSpaceSwipe(3)
        assertEquals(5, cursor)
        latinIME.mKeyboardActionListener.onHorizontalSpaceSwipe(1)
        assertEquals(5, cursor)
    }

    // ------- helper functions ---------

    // should be called before every test, so the same state is guaranteed
    @BeforeTest
    fun reset() {
        // reset input connection & facilitator
        currentScript = ScriptUtils.SCRIPT_LATIN
        ShadowInputMethodService.reset()
        lastAddedWord = ""
        keyboardSwitcherEvents.clear()
        shiftStateUpdates = 0
        toggles.clear()
        emojiGrid = FakeEmojiGrid()
        emojiGrid.shown = false
        emojiKeyNavigation = EmojiKeyNavigation(emojiGrid)
        stripEmoji = FakeEmojiGrid.strip(3)
        stripEmoji.shown = false
        stripKeyNavigation = EmojiKeyNavigation(stripEmoji, EmojiKeyNavigation.Surface.SUGGESTION_STRIP)
        shownKeyboard = null

        // reset settings
        latinIME.prefs().edit { clear() }
        SubtypeSettings.reloadEnabledSubtypes(latinIME)
        enableOtherInputMethods()

        setText("") // (re)sets selection and composing word
    }

    private fun chainInput(text: String) = text.forEach { input(it.code) }

    private fun input(char: Char) = input(char.code)

    private fun input(codePoint: Int) {
        require(codePoint > 0) { "not a codePoint: $codePoint" }
        val oldBefore = textBeforeCursor
        val oldAfter = textAfterCursor
        val insert = StringUtils.newSingleCodePointString(codePoint)
        val phantomSpaceToInsert = if (spaceState == SpaceState.PHANTOM) " " else ""
        val oldIsAtEnd = !composer.isCursorFrontOrMiddleOfComposingWord

        latinIME.onEvent(Event.createEventForCodePointFromUnknownSource(codePoint))
        handleMessages()

        if (!latinIME.prefs().getString(Settings.PREF_SELECTED_SUBTYPE, "")!!.contains("CombiningRules") // check fails if combiner merges symbols
            && !(codePoint == Constants.CODE_SPACE && oldBefore.lastOrNull() == ' ') // check fails when 2 spaces are converted into a period
            && !latinIME.mInputLogic.mSuggestedWords.mWillAutoCorrect // autocorrect obviously creates inconsistencies
            ) {
            if (phantomSpaceToInsert.isEmpty())
                assertEquals(oldBefore + insert, textBeforeCursor)
            else // in some cases autospace might be suppressed
                assert(oldBefore + phantomSpaceToInsert + insert == textBeforeCursor || oldBefore + insert == textBeforeCursor)
        }
        assertEquals(oldAfter, textAfterCursor)
        assertEquals(textBeforeCursor + textAfterCursor, getTextFromConnection())
        if (composer.isComposingWord) // if we're not composing any more cursor is always at the end
            assertEquals(oldIsAtEnd, !composer.isCursorFrontOrMiddleOfComposingWord)
        checkConnectionConsistency()
    }

    /** Presses a key on a hardware keyboard with hardware keyboard support on; does not handle the posted messages. */
    private fun hardwareKeyPress(keyCode: Int, metaState: Int = 0): Boolean {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        return latinIME.onKeyDown(keyCode, KeyEvent(0, 0, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
    }

    /**
     * The text before the cursor is an inline emoji search: the keyboard shows the search's action key, and the
     * suggestion strip shows the [results]. Entering one of them picks it as a tap on the strip does.
     */
    private fun startInlineEmojiSearch(results: List<String>, variants: Map<Int, List<String>> = emptyMap()) {
        val emojiDictionary = InputLogic::class.java.getDeclaredField("mEmojiDictionaryFacilitator").apply { isAccessible = true }
        emojiDictionary.set(inputLogic, Mockito.mock(SingleDictionaryFacilitator::class.java))
        val id = Mockito.mock(KeyboardId::class.java)
        Mockito.`when`(id.internalAction).thenReturn(KeyboardLayoutSet.InternalAction(KeyCode.INLINE_EMOJI_SEARCH_DONE, ""))
        Mockito.`when`(id.element).thenReturn(KeyboardElement.ALPHABET)
        val keyboard = Mockito.mock(Keyboard::class.java)
        Keyboard::class.java.getField("mId").apply { isAccessible = true }.set(keyboard, id)
        shownKeyboard = keyboard
        fun pick(emoji: String) = latinIME.pickSuggestionManually(SuggestedWordInfo(emoji, "", SuggestedWordInfo.MAX_SCORE,
            SuggestedWordInfo.KIND_CORRECTION, null, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE))
        stripEmoji = FakeEmojiGrid.strip(results.size, withVariants = variants.keys)
        stripEmoji.onEnter = { pick(results[it]) }
        stripEmoji.onEnterVariant = { pick(variants.getValue(stripEmoji.selected)[it]) }
        stripKeyNavigation = EmojiKeyNavigation(stripEmoji, EmojiKeyNavigation.Surface.SUGGESTION_STRIP)
    }

    /** Left Alt + K as the Clicks Power Keyboard sends it: both down with Alt's meta state, released with none. */
    private fun pressEmojiChord() {
        assertEquals(false, hardwareKeyDown(KeyEvent.KEYCODE_ALT_LEFT, ALT))
        assertEquals(true, hardwareKeyDown(KeyEvent.KEYCODE_K, ALT))
        assertEquals(true, hardwareKeyUp(KeyEvent.KEYCODE_K))
        assertEquals(false, hardwareKeyUp(KeyEvent.KEYCODE_ALT_LEFT))
    }

    private fun hardwareKeyDown(keyCode: Int, metaState: Int = 0, repeatCount: Int = 0): Boolean {
        val handled = latinIME.onKeyDown(keyCode, KeyEvent(0, 0, KeyEvent.ACTION_DOWN, keyCode, repeatCount, metaState))
        handleMessages()
        return handled
    }

    private fun hardwareKeyUp(keyCode: Int, metaState: Int = 0): Boolean {
        val handled = latinIME.onKeyUp(keyCode, KeyEvent(0, 0, KeyEvent.ACTION_UP, keyCode, 0, metaState))
        handleMessages()
        return handled
    }

    /** Presses and releases each key, and checks that the input method takes both. */
    private fun assertTakenOnPressAndRelease(vararg keyCodes: Int) = keyCodes.forEach {
        assertEquals(true, hardwareKeyDown(it), "press of ${KeyEvent.keyCodeToString(it)}")
        assertEquals(true, hardwareKeyUp(it), "release of ${KeyEvent.keyCodeToString(it)}")
    }

    /** Hardware keyboard support on, English (US) and Dutch enabled, in this order, and English selected. */
    private fun enableEnglishAndDutch(): Pair<InputMethodSubtype, InputMethodSubtype> {
        latinIME.prefs().edit { putBoolean(Settings.PREF_ENABLE_HARDWARE_KEYBOARD, true) }
        val english = SubtypeSettings.getResourceSubtypesForLocale("en-US".constructLocale()).first()
        val dutch = SubtypeSettings.getResourceSubtypesForLocale("nl".constructLocale()).first()
        SubtypeSettings.addEnabledSubtype(latinIME.prefs(), english)
        SubtypeSettings.addEnabledSubtype(latinIME.prefs(), dutch)
        latinIME.switchToSubtype(english)
        assertEquals(listOf(english, dutch), SubtypeSettings.getEnabledSubtypes(true))
        return english to dutch
    }

    private fun enableOtherInputMethods(vararg inputMethods: InputMethodInfo) {
        val imm = RichInputMethodManager.getInstance().inputMethodManager
        Shadow.extract<ShadowInputMethodManager2>(imm).setEnabledInputMethodInfoList(listOf(*inputMethods))
    }

    private fun keyboard(packageName: String) = inputMethod(packageName, auxiliary = false)

    /** Voice input methods have only auxiliary subtypes. */
    private fun voiceInput(packageName: String) = inputMethod(packageName, auxiliary = true)

    // InputMethodInfo can't be built with subtypes through the public API
    /** With [auxiliary] null the input method has no subtypes. */
    private fun inputMethod(packageName: String, auxiliary: Boolean?): InputMethodInfo {
        val info = Mockito.mock(InputMethodInfo::class.java)
        Mockito.`when`(info.packageName).thenReturn(packageName)
        Mockito.`when`(info.id).thenReturn("$packageName/.Ime")
        if (auxiliary == null) {
            Mockito.`when`(info.subtypeCount).thenReturn(0)
            return info
        }
        val subtype = InputMethodSubtype.InputMethodSubtypeBuilder().setSubtypeLocale("en").setIsAuxiliary(auxiliary).build()
        Mockito.`when`(info.subtypeCount).thenReturn(1)
        Mockito.`when`(info.getSubtypeAt(0)).thenReturn(subtype)
        return info
    }

    private fun currentSubtype() = RichInputMethodManager.getInstance().currentSubtype.rawSubtype

    // Robolectric's key character map returns a character for space and enter even with ctrl or alt pressed,
    // so a real KeyEvent can't show what a device returns
    private fun mockHardwareKeyWithoutCharacter(keyCode: Int, metaState: Int): KeyEvent {
        val event = Mockito.mock(KeyEvent::class.java)
        Mockito.`when`(event.action).thenReturn(KeyEvent.ACTION_DOWN)
        Mockito.`when`(event.keyCode).thenReturn(keyCode)
        Mockito.`when`(event.metaState).thenReturn(metaState)
        Mockito.`when`(event.isCtrlPressed).thenReturn(metaState and KeyEvent.META_CTRL_ON != 0)
        Mockito.`when`(event.isAltPressed).thenReturn(metaState and KeyEvent.META_ALT_ON != 0)
        Mockito.`when`(event.unicodeChar).thenReturn(0)
        return event
    }

    private fun functionalKeyPress(keyCode: Int) {
        require(keyCode < 0) { "not a functional key code: $keyCode" }
        latinIME.onEvent(Event.createSoftwareKeypressEvent(Event.NOT_A_CODE_POINT, keyCode, 0, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false))
        handleMessages()
        checkConnectionConsistency()
    }

    // almost the same as codePoint input, but calls different latinIME function
    private fun input(insert: String) {
        val oldBefore = textBeforeCursor
        val oldAfter = textAfterCursor
        val phantomSpaceToInsert = if (spaceState == SpaceState.PHANTOM) " " else ""

        latinIME.onTextInput(insert)
        handleMessages()

        if (phantomSpaceToInsert.isEmpty())
            assertEquals(oldBefore + insert, textBeforeCursor)
        else // in some cases autospace might be suppressed
            assert(oldBefore + phantomSpaceToInsert + insert == textBeforeCursor || oldBefore + insert == textBeforeCursor)
        assert(oldBefore + insert == textBeforeCursor || "$oldBefore $insert" == textBeforeCursor)
        assertEquals(oldAfter, textAfterCursor)
        assertEquals(textBeforeCursor + textAfterCursor, getTextFromConnection())
        checkConnectionConsistency()
    }

    private fun getWordAtCursor() = connection.getWordRangeAtCursor(settingsValues.mSpacingAndPunctuations, currentScript)?.mWord

    private fun setCursorPosition(start: Int, end: Int = start, weirdTextField: Boolean = false) {
        val ei = EditorInfo()
        ei.inputType = currentInputType
        ei.initialSelStart = start
        ei.initialSelEnd = end
        // imeOptions should not matter

        // adjust text in inputConnection first, otherwise fixLyingCursorPosition will move cursor
        // to the end of the text
        val fullText = textBeforeCursor + selectedText + textAfterCursor
        assertEquals(fullText, getTextFromConnection())

        // need to update ic before, otherwise when reloading text cache from ic, ric will load wrong text before cursor
        val oldStart = selectionStart
        val oldEnd = selectionEnd
        selectionStart = start
        selectionEnd = end
        assertEquals(fullText, textBeforeCursor + selectedText + textAfterCursor)

        latinIME.onUpdateSelection(oldStart, oldEnd, start, end, composingStart, composingEnd)
        handleMessages()

        if (weirdTextField) {
            latinIME.mHandler.onStartInput(ei, true) // essentially does nothing
            latinIME.mHandler.onStartInputView(ei, true) // does the thing
            handleMessages()
        }

        assertEquals(fullText, getTextFromConnection())
        assertEquals(start, selectionStart)
        assertEquals(end, selectionEnd)
        checkConnectionConsistency()
    }

    // assumes we have nothing selected
    private fun getCursorPosition(): Int {
        assertEquals(cursor, connection.expectedSelectionStart)
        assertEquals(cursor, connection.expectedSelectionEnd)
        return cursor
    }

    // just sets the text and starts input so connection it set up correctly
    private fun setText(newText: String) {
        ShadowInputMethodService.text = newText
        selectionStart = newText.length
        selectionEnd = selectionStart
        composingStart = -1
        composingStart = -1

        // we need to start input to notify that something changed
        // restarting is false, so this is seen as a new text field
        val ei = EditorInfo()
        ei.inputType = currentInputType
        ei.imeOptions = ShadowInputMethodService.currentImeOptions
        latinIME.mHandler.onStartInput(ei, false)
        latinIME.mHandler.onStartInputView(ei, false)
        handleMessages() // this is important so the composing span is set correctly
        checkConnectionConsistency()
    }

    // like selecting a suggestion from strip
    private fun pickSuggestion(suggestion: String) {
        val info = SuggestedWordInfo(suggestion, "", 0, 0, null, 0, 0)
        latinIME.pickSuggestionManually(info)
        checkConnectionConsistency()
    }

    // only works when autocorrect is on, separator after word is required
    private fun getAutocorrectedWithSpaceAfter(suggestion: String, typedWord: String?) {
        val info = SuggestedWordInfo(suggestion, "", 0, 0, null, 0, 0)
        val typedInfo = SuggestedWordInfo(typedWord, "", 0, 0, null, 0, 0)
        val sw = SuggestedWords(ArrayList(listOf(typedInfo, info)), null, typedInfo, false, true, false, 0, 0)
        latinIME.mInputLogic.setSuggestedWords(sw) // this prepares for autocorrect
        input(' ')
        checkConnectionConsistency()
    }

    private fun glideTypingInput(word: String) {
        val info = SuggestedWordInfo(word, "", 0, 0, null, 0, 0)
        val sw = SuggestedWords(ArrayList(listOf(info)), null, info, true, false, false, 0, 0)
        latinIME.mInputLogic.onUpdateTailBatchInputCompleted(settingsValues, sw, KeyboardSwitcher.getInstance())
    }

    private fun checkConnectionConsistency() {
        // RichInputConnection only has composing text up to cursor, but InputConnection has full composing text
        val expectedConnectionComposingText = if (composingStart == -1 || composingEnd == -1) ""
        else text.substring(composingStart, min(composingEnd, selectionEnd))
        assert(composingText.startsWith(expectedConnectionComposingText))
        // RichInputConnection only returns text up to cursor
        val textBeforeComposingText = if (composingStart == -1) textBeforeCursor else text.substring(0, composingStart)

        println("consistency: $selectionStart, ${connection.expectedSelectionStart}, $selectionEnd, ${connection.expectedSelectionEnd}, $textBeforeComposingText, " +
                "$connectionTextBeforeComposingText, $composingText, $connectionComposingText, $textBeforeCursor, ${connection.getTextBeforeCursor(textBeforeCursor.length, 0)}" +
                ", $textAfterCursor, ${connection.getTextAfterCursor(textAfterCursor.length, 0)}")
        assertEquals(selectionStart, connection.expectedSelectionStart)
        assertEquals(selectionEnd, connection.expectedSelectionEnd)
        assertEquals(textBeforeComposingText, connectionTextBeforeComposingText)
        assertEquals(expectedConnectionComposingText, connectionComposingText)
        assertEquals(textBeforeCursor, connection.getTextBeforeCursor(textBeforeCursor.length, 0).toString())
        assertEquals(textAfterCursor, connection.getTextAfterCursor(textAfterCursor.length, 0).toString())
    }

    private fun getTextFromConnection() =
        connection.getTextBeforeCursor(100, 0).toString() + (connection.getSelectedText(0) ?: "") + connection.getTextAfterCursor(100, 0)

    private fun setInputType(inputType: Int) {
        // set text to actually apply input type
        currentInputType = inputType
        setText(text)
    }

    // always need to handle messages for proper simulation
    private fun handleMessages() {
        while (messages.isNotEmpty()) {
            latinIME.mHandler.handleMessage(messages.first())
            messages.removeAt(0)
        }
        while (delayedMessages.isNotEmpty()) {
            val msg = delayedMessages.first()
            if (msg.what != 2) // MSG_UPDATE_SUGGESTION_STRIP, we want to ignore it because it's irrelevant and has a 500 ms timeout
                latinIME.mHandler.handleMessage(delayedMessages.first())
            delayedMessages.removeAt(0)
            // delayed messages may post further messages, handle before next delayed message
            while (messages.isNotEmpty()) {
                latinIME.mHandler.handleMessage(messages.first())
                messages.removeAt(0)
            }
        }
        assertEquals(0, messages.size)
        assertEquals(0, delayedMessages.size)
    }

}

private var currentScript = ScriptUtils.SCRIPT_LATIN
private const val CTRL = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
private const val SHIFT = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
private const val ALT = KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
private val messages = mutableListOf<Message>() // for latinIME / ShadowInputMethodService
private val delayedMessages = mutableListOf<Message>() // for latinIME / ShadowInputMethodService
private val keyboardSwitcherEvents = mutableListOf<Event>() // events that reached the software keyboard's layout state
private var shiftStateUpdates = 0 // immediate shift state updates of the software keyboard
private val toggles = mutableListOf<KeyboardSwitcher.KeyboardSwitchState>() // KeyboardSwitcher.onToggleKeyboard
private var emojiGrid = FakeEmojiGrid() // the emoji view, toggling emoji shows or hides it
private var emojiKeyNavigation: EmojiKeyNavigation? = null
private var stripEmoji = FakeEmojiGrid.strip(3) // inline emoji search results in the suggestion strip, shown or not
private var stripKeyNavigation: EmojiKeyNavigation? = null
private var shownKeyboard: Keyboard? = null // KeyboardSwitcher.getKeyboard, null as without a keyboard view

// Shadows are handled by Robolectric. @Implementation overrides built-in functionality.
// This is used for avoiding crashes (LocaleManagerCompat, InputMethodManager, KeyboardSwitcher)
// and for simulating system stuff (InputMethodService for controlling the InputConnection, which
// more or less is the contents of the text field), and for setting the current script in
// KeyboardSwitcher without having to care about InputMethodSubtypes

@Implements(Handler::class)
class ShadowHandler {
    @Implementation
    fun sendMessage(message: Message) {
        messages.add(message)
    }
    @Implementation
    fun sendMessageDelayed(message: Message, delay: Long) {
        delayedMessages.add(message)
    }
}

@Implements(KeyboardSwitcher::class)
class ShadowKeyboardSwitcher {
    @RealObject
    private lateinit var realKeyboardSwitcher: KeyboardSwitcher
    @Implementation
    // basically only needed for null check
    fun getMainKeyboardView(): MainKeyboardView = Mockito.mock(MainKeyboardView::class.java)
    @Implementation
    // only affects view
    fun setKeyboard(keyboardId: Int, toggleState: KeyboardSwitcher.KeyboardSwitchState) = Unit
    @Implementation
    // only affects view
    fun setOneHandedModeEnabled(enabled: Boolean, force: Boolean) = Unit
    @Implementation
    fun getCurrentKeyboardScript() = currentScript
    @Implementation
    fun getEmojiKeyNavigation() = emojiKeyNavigation
    @Implementation
    fun getSuggestionStripKeyNavigation() = stripKeyNavigation
    @Implementation
    fun getKeyboard() = shownKeyboard
    @Implementation
    // only affects view, and the shown keyboard of a test stays as it is
    fun loadKeyboard(editorInfo: EditorInfo, settingsValues: SettingsValues, currentAutoCapsState: Int,
                     currentRecapitalizeState: RecapitalizeMode?, internalAction: KeyboardLayoutSet.InternalAction?) = Unit
    @Implementation
    fun onToggleKeyboard(toggleState: KeyboardSwitcher.KeyboardSwitchState) {
        toggles.add(toggleState)
        if (toggleState == KeyboardSwitcher.KeyboardSwitchState.EMOJI) emojiGrid.shown = !emojiGrid.shown
    }
    @Implementation
    fun onEvent(event: Event, currentAutoCapsState: Int, currentRecapitalizeState: RecapitalizeMode?) {
        keyboardSwitcherEvents.add(event)
        reflector(KeyboardSwitcherReflector::class.java, realKeyboardSwitcher)
            .onEvent(event, currentAutoCapsState, currentRecapitalizeState)
    }
    @Implementation
    fun updateShiftState(autoCapsFlags: Int, recapitalizeMode: RecapitalizeMode?) {
        shiftStateUpdates++
        reflector(KeyboardSwitcherReflector::class.java, realKeyboardSwitcher)
            .updateShiftState(autoCapsFlags, recapitalizeMode)
    }
}

@ForType(KeyboardSwitcher::class)
interface KeyboardSwitcherReflector {
    @Direct
    fun onEvent(event: Event, currentAutoCapsState: Int, currentRecapitalizeState: RecapitalizeMode?)
    @Direct
    fun updateShiftState(autoCapsFlags: Int, recapitalizeMode: RecapitalizeMode?)
}

@Implements(DictionaryFacilitatorImpl::class)
class ShadowFacilitator2 {
    @Implementation
    fun addToUserHistory(suggestion: String, wasAutoCapitalized: Boolean,
                         ngramContext: NgramContext, timeStampInSeconds: Long,
                         blockPotentiallyOffensive: Boolean) {
        lastAddedWord = suggestion
    }
    companion object {
        var lastAddedWord = ""
    }
}
