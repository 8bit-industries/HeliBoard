// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.dictionarypack.DictionaryPackConstants
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.spellcheck.AndroidSpellCheckerService
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 *  The identity this fork installs under, as Android's package manager sees it.
 *  It must differ from upstream's in everything Android requires to be unique on a device,
 *  or the build can't be installed next to the store version of HeliBoard.
 */
@RunWith(RobolectricTestRunner::class)
class AppIdentityTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val isDebugBuild = BuildConfig.BUILD_TYPE == "debug" || BuildConfig.BUILD_TYPE == "debugNoMinify"
    private val expectedAppId = if (isDebugBuild) "ebi.industries.keyboard.debug" else "ebi.industries.keyboard"

    @Test fun appIdIsTheForksOwn() {
        assertEquals(expectedAppId, context.packageName)
    }

    @Test fun appAndKeyboardAreListedUnderTheForksName() {
        val expectedName = if (isDebugBuild) "8bit keyboard debug" else "8bit keyboard"
        val packageManager = context.packageManager
        val keyboard = packageManager.getServiceInfo(ComponentName(context, LatinIME::class.java), 0)

        assertEquals(expectedName, context.applicationInfo.loadLabel(packageManager).toString())
        assertEquals(expectedName, keyboard.loadLabel(packageManager).toString())
    }

    // Android lists spell checkers by this label only, so upstream's name would give two identical entries
    @Test fun spellCheckerIsListedUnderTheForksName() {
        val expectedName = if (isDebugBuild) "8bit keyboard debug Spell Checker" else "8bit keyboard Spell Checker"
        val packageManager = context.packageManager
        val spellChecker = packageManager.getServiceInfo(ComponentName(context, AndroidSpellCheckerService::class.java), 0)

        assertEquals(expectedName, spellChecker.loadLabel(packageManager).toString())
    }

    // Android refuses to install an app that declares an authority another installed app already has
    @Test fun contentProviderAuthoritiesBelongToTheAppId() {
        val providers = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PROVIDERS).providers.orEmpty()
        val authorities = providers.flatMap { it.authority.split(';') }

        assertTrue("$expectedAppId.clipprovider" in authorities, "clipboard provider missing in $authorities")
        assertTrue("$expectedAppId.provider" in authorities, "gesture data provider missing in $authorities")
        assertEquals(emptyList(), authorities.filterNot { it.startsWith("$expectedAppId.") })
    }

    // the keyboard reloads its dictionaries on this broadcast, which should not happen for changes in another install
    @Test fun newDictionaryBroadcastIsNotSharedWithOtherInstalls() {
        assertEquals("$expectedAppId.dictionarypack.aosp.newdict", DictionaryPackConstants.NEW_DICTIONARY_INTENT_ACTION)
    }
}
