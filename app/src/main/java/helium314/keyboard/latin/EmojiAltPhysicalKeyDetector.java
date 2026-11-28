/*
 * Copyright (C) 2014 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */

package helium314.keyboard.latin;

import android.content.res.Resources;
import helium314.keyboard.latin.utils.Log;
import android.util.Pair;
import android.view.KeyEvent;

import androidx.annotation.NonNull;

import helium314.keyboard.keyboard.KeyboardSwitcher;
import helium314.keyboard.latin.settings.Settings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * A class for detecting Emoji-Alt physical key.
 * A hotkey that is a modifier, e.g. Left Alt, acts when it is released without another key pressed in between.
 * A hotkey that is a chord ending in another key, e.g. Alt+K, acts when that key is pressed, and takes the key: its
 * press and release go nowhere else.
 */
public final class EmojiAltPhysicalKeyDetector {
    private static final String TAG = "EmojiAltPhysKeyDetector";
    private static final boolean DEBUG = false;

    private final List<EmojiHotKeys> mHotKeysList;

    private static class HotKeySet extends HashSet<Pair<Integer, Integer>> { }

    private abstract static class EmojiHotKeys {
        private final String mName;
        private final HotKeySet mKeySet;

        boolean mCanFire;
        int mMetaState;
        // the key that ended a chord, its release is taken too
        int mTakenKeyCode = KeyEvent.KEYCODE_UNKNOWN;

        public EmojiHotKeys(final String name, HotKeySet keySet) {
            mName = name;
            mKeySet = keySet;
            mCanFire = false;
        }

        /** @return whether the key is taken */
        public boolean onKeyDown(@NonNull final KeyEvent keyEvent) {
            if (DEBUG) {
                Log.d(TAG, "EmojiHotKeys.onKeyDown() - " + mName + " - considering " + keyEvent);
            }

            if (keyEvent.getKeyCode() == mTakenKeyCode && keyEvent.getRepeatCount() == 0) {
                // a new press: the release of the chord was lost, e.g. it went to another window
                mTakenKeyCode = KeyEvent.KEYCODE_UNKNOWN;
            }
            final Pair<Integer, Integer> key =
                    Pair.create(keyEvent.getKeyCode(), keyEvent.getMetaState());
            // Caps Lock, Num Lock and Scroll Lock do not change a chord
            final Pair<Integer, Integer> chord = Pair.create(keyEvent.getKeyCode(), keyEvent.getMetaState()
                    & ~(KeyEvent.META_CAPS_LOCK_ON | KeyEvent.META_NUM_LOCK_ON | KeyEvent.META_SCROLL_LOCK_ON));
            if (mKeySet.contains(chord) && !KeyEvent.isModifierKey(keyEvent.getKeyCode())) {
                // a chord: act once on the press, also when the key is held
                mCanFire = false;
                mTakenKeyCode = keyEvent.getKeyCode();
                if (keyEvent.getRepeatCount() == 0) {
                    action();
                }
                return true;
            }
            if (mKeySet.contains(key)) {
                if (DEBUG) {
                   Log.d(TAG, "EmojiHotKeys.onKeyDown() - " + mName + " - enabling action");
                }
                mCanFire = true;
                mMetaState = keyEvent.getMetaState();
            } else if (mCanFire) {
                if (DEBUG) {
                   Log.d(TAG, "EmojiHotKeys.onKeyDown() - " + mName + " - disabling action");
                }
                mCanFire = false;
            }
            return false;
        }

        /** @return whether the key is taken */
        public boolean onKeyUp(@NonNull final KeyEvent keyEvent) {
            if (DEBUG) {
                Log.d(TAG, "EmojiHotKeys.onKeyUp() - " + mName + " - considering " + keyEvent);
            }

            final int keyCode = keyEvent.getKeyCode();
            if (keyCode == mTakenKeyCode) {
                mTakenKeyCode = KeyEvent.KEYCODE_UNKNOWN;
                return true;
            }
            int metaState = keyEvent.getMetaState();
            if (KeyEvent.isModifierKey(keyCode)) {
                 // Try restoring meta stat in case the released key was a modifier.
                 // I am sure one can come up with scenarios to break this, but it
                 // seems to work well in practice.
                 metaState |= mMetaState;
            }

            final Pair<Integer, Integer> key = Pair.create(keyCode, metaState);
            if (mKeySet.contains(key)) {
                if (mCanFire) {
                    if (!keyEvent.isCanceled()) {
                        if (DEBUG) {
                            Log.d(TAG, "EmojiHotKeys.onKeyUp() - " + mName + " - firing action");
                        }
                        action();
                    } else {
                        // This key up event was a part of key combinations and
                        // should be ignored.
                        if (DEBUG) {
                            Log.d(TAG, "EmojiHotKeys.onKeyUp() - " + mName + " - canceled, ignoring action");
                        }
                    }
                    mCanFire = false;
                }
            }

            if (mCanFire) {
                if (DEBUG) {
                    Log.d(TAG, "EmojiHotKeys.onKeyUp() - " + mName + " - disabling action");
                }
                mCanFire = false;
            }
            return false;
        }

        protected abstract void action();
    }

    public EmojiAltPhysicalKeyDetector(@NonNull final Resources resources) {
        mHotKeysList = new ArrayList<>();

        final HotKeySet emojiSwitchSet = parseHotKeys(
                resources, R.array.keyboard_switcher_emoji);
        final EmojiHotKeys emojiHotKeys = new EmojiHotKeys("emoji", emojiSwitchSet) {
            @Override
            protected void action() {
                final KeyboardSwitcher switcher = KeyboardSwitcher.getInstance();
                switcher.onToggleKeyboard(KeyboardSwitcher.KeyboardSwitchState.EMOJI);
            }
        };
        mHotKeysList.add(emojiHotKeys);

        final HotKeySet symbolsSwitchSet = parseHotKeys(
                resources, R.array.keyboard_switcher_symbols_shifted);
        final EmojiHotKeys symbolsHotKeys = new EmojiHotKeys("symbols", symbolsSwitchSet) {
            @Override
            protected void action() {
                final KeyboardSwitcher switcher = KeyboardSwitcher.getInstance();
                switcher.onToggleKeyboard(KeyboardSwitcher.KeyboardSwitchState.SYMBOLS_SHIFTED);
            }
        };
        mHotKeysList.add(symbolsHotKeys);
    }

    /** Must see every key press, a key pressed together with a modifier hotkey cancels it. @return whether the key is taken */
    public boolean onKeyDown(@NonNull final KeyEvent keyEvent) {
        if (DEBUG) {
            Log.d(TAG, "onKeyDown(): " + keyEvent);
        }

        boolean taken = false;
        if (shouldProcessEvent(keyEvent)) {
            for (EmojiHotKeys hotKeys : mHotKeysList) {
                taken |= hotKeys.onKeyDown(keyEvent);
            }
        }
        return taken;
    }

    /** @return whether the key is taken */
    public boolean onKeyUp(@NonNull final KeyEvent keyEvent) {
        if (DEBUG) {
            Log.d(TAG, "onKeyUp(): " + keyEvent);
        }

        boolean taken = false;
        if (shouldProcessEvent(keyEvent)) {
            for (EmojiHotKeys hotKeys : mHotKeysList) {
                taken |= hotKeys.onKeyUp(keyEvent);
            }
        }
        return taken;
    }

    private static boolean shouldProcessEvent(@NonNull final KeyEvent keyEvent) {
        if (!Settings.getValues().mEnableEmojiAltPhysicalKey) {
            // The feature is disabled.
            if (DEBUG) {
                Log.d(TAG, "shouldProcessEvent(): Disabled");
            }
            return false;
        }

        return true;
    }

    private static HotKeySet parseHotKeys(
            @NonNull final Resources resources, final int resourceId) {
        final HotKeySet keySet = new HotKeySet();
        final String name = resources.getResourceEntryName(resourceId);
        final String[] values = resources.getStringArray(resourceId);
        for (int i = 0; values != null && i < values.length; i++) {
            String[] valuePair = values[i].split(",");
            if (valuePair.length != 2) {
                Log.w(TAG, "Expected 2 integers in " + name + "[" + i + "] : " + values[i]);
            }
            try {
                final int keyCode = Integer.parseInt(valuePair[0]);
                final int metaState = Integer.parseInt(valuePair[1]);
                final Pair<Integer, Integer> key = Pair.create(
                        keyCode, KeyEvent.normalizeMetaState(metaState));
                keySet.add(key);
            } catch (NumberFormatException e) {
                Log.w(TAG, "Failed to parse " + name + "[" + i + "] : " + values[i], e);
            }
        }
        return keySet;
    }
}
