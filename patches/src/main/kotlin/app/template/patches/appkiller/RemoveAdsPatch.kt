package app.template.patches.appkiller

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.string
import app.template.patches.shared.Constants.COMPATIBILITY_APP_KILLER
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private val removeAdsResourcePatch = resourcePatch(default = false) {
    compatibleWith(COMPATIBILITY_APP_KILLER)

    execute {
        document("res/layout/activity_result.xml").use { resultLayout ->
            listOf("cv_ad_container", "fl_ad_container").forEach { id ->
                val container = resultLayout.findViewByAndroidId(id)
                container.setAttribute("android:visibility", "gone")
                container.setAttribute("android:layout_width", "0dp")
                container.setAttribute("android:layout_height", "0dp")
            }
        }

        document("res/menu/toolbar_home.xml").use { menu ->
            val rateItem = menu.getElementsByTagName("item").let { items ->
                (0 until items.length)
                    .mapNotNull { items.item(it) as? org.w3c.dom.Element }
                    .firstOrNull { it.getAttribute("android:id") == "@id/menu_rate_us" }
            } ?: throw IllegalStateException("Required toolbar menu item @id/menu_rate_us was not found.")
            rateItem.setAttribute("android:visible", "false")
        }

        listOf(
            "res/layout/view_admob_ad_unified1.xml",
            "res/layout/view_admob_ad_unified_big.xml",
        ).forEach { path ->
            document(path).use { layout ->
                layout.documentElement.setAttribute("android:visibility", "gone")
                layout.documentElement.setAttribute("android:layout_width", "0dp")
                layout.documentElement.setAttribute("android:layout_height", "0dp")
            }
        }
    }
}

@Suppress("unused")
val removeAdsPatch = bytecodePatch(
    name = "Strip all ads",
    description = "Disables App Killer ads, cross-promotion, and upgrade and rating prompts.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_APP_KILLER)
    dependsOn(removeAdsResourcePatch)

    execute {
        listOf(
            mobileAdsInitializeFingerprint,
            mobileAdsInitializeWithCallbackFingerprint,
            bannerAndNativeAdLoaderFingerprint,
            nativeAdRequestFingerprint,
            *interstitialLoaderFingerprints.toTypedArray(),
        ).forEach { fingerprint ->
            fingerprint.method.addInstructions(0, "return-void")
        }

        cleanPhoneClickFingerprint.method.addInstructions(0, "return-void")
        cleanPromoUpdaterFingerprint.method.addInstructions(0, "return-void")
        premiumDialogFingerprint.method.addInstructions(0, "return-void")

        val menuMethod = homeMenuFingerprint.method
        val inflateIndex = menuMethod.implementation?.instructions?.indexOfFirst { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is MethodReference &&
                reference.definingClass == "Landroid/view/MenuInflater;" &&
                reference.name == "inflate"
        } ?: -1
        check(inflateIndex >= 0) {
            "Could not locate toolbar menu inflation in MainA.onCreateOptionsMenu."
        }
        menuMethod.addInstructions(inflateIndex + 1, "const/4 v0, 0x1\nreturn v0")
    }
}

private const val mainActivity = "Lcom/killapps/closeapps/closerunningapps/main/MainA;"

private val mobileAdsInitializeFingerprint = Fingerprint(
    definingClass = "Lcom/google/android/gms/ads/MobileAds;",
    name = "initialize",
    returnType = "V",
    parameters = listOf("Landroid/content/Context;"),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
)

private val mobileAdsInitializeWithCallbackFingerprint = Fingerprint(
    definingClass = "Lcom/google/android/gms/ads/MobileAds;",
    name = "initialize",
    returnType = "V",
    parameters = listOf(
        "Landroid/content/Context;",
        "Lcom/google/android/gms/ads/initialization/OnInitializationCompleteListener;",
    ),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
)

private val bannerAndNativeAdLoaderFingerprint = Fingerprint(
    returnType = "V",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    custom = { method, _ ->
        method.parameterTypes.size == 4 &&
            method.parameterTypes[0].toString() == "Landroid/app/Activity;" &&
            method.parameterTypes[1].toString() == "Landroid/widget/FrameLayout;" &&
            method.parameterTypes[2].toString() == "Ljava/lang/String;" &&
            method.parameterTypes[3].toString().startsWith("L")
    },
    filters = listOf(
        methodCall(
            definingClass = "Landroid/text/TextUtils;",
            name = "isEmpty",
        ),
        methodCall(
            definingClass = "Ljava/util/ArrayList;",
            name = "get",
        ),
        methodCall(
            definingClass = "Ljava/lang/String;",
            name = "equals",
        ),
    ),
)

private val nativeAdRequestFingerprint = Fingerprint(
    returnType = "V",
    parameters = emptyList(),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    filters = listOf(
        methodCall(
            definingClass = "Lcom/google/android/gms/ads/AdLoader\$Builder;",
            name = "forNativeAd",
        ),
        methodCall(
            definingClass = "Lcom/google/android/gms/ads/AdLoader\$Builder;",
            name = "withNativeAdOptions",
        ),
        methodCall(
            definingClass = "Lcom/google/android/gms/ads/AdLoader\$Builder;",
            name = "withAdListener",
        ),
        methodCall(
            definingClass = "Lcom/google/android/gms/ads/AdLoader;",
            name = "loadAd",
        ),
    ),
)

private val interstitialLoaderFingerprints = listOf(
    "ca-app-pub-8364346218942106/3337780982",
    "ca-app-pub-8364346218942106/5633585881",
    "ca-app-pub-8364346218942106/8259749224",
    "ca-app-pub-8364346218942106/3853636367",
    "ca-app-pub-8364346218942106/7293671008",
).map { adUnitId ->
    Fingerprint(
        returnType = "V",
        parameters = emptyList(),
        accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
        filters = listOf(
            string(adUnitId),
            methodCall(
                definingClass = "Lcom/google/android/gms/ads/interstitial/InterstitialAd;",
                name = "load",
            ),
        ),
    )
}

private val cleanPhoneClickFingerprint = Fingerprint(
    definingClass = mainActivity,
    name = "onCleanPhoneClick",
    returnType = "V",
    parameters = listOf("Landroid/view/View;"),
    accessFlags = listOf(AccessFlags.PUBLIC),
)

private val cleanPromoUpdaterFingerprint = Fingerprint(
    definingClass = mainActivity,
    returnType = "V",
    parameters = emptyList(),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    filters = listOf(
        string("com.cleanmyphone.cleanmyandroid.freeupspace"),
        methodCall(
            definingClass = "Landroid/view/View;",
            name = "setVisibility",
        ),
        methodCall(
            definingClass = "Landroid/content/pm/PackageManager;",
            name = "getLaunchIntentForPackage",
        ),
    ),
)

private val premiumDialogFingerprint = Fingerprint(
    definingClass = mainActivity,
    returnType = "V",
    parameters = emptyList(),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    filters = listOf(
        string("close_apps_premium"),
        methodCall(
            definingClass = "Lcom/android/billingclient/api/ProductDetails;",
            name = "getOneTimePurchaseOfferDetails",
        ),
        methodCall(
            definingClass = "Landroid/app/Dialog;",
            name = "show",
        ),
    ),
)

private val homeMenuFingerprint = Fingerprint(
    definingClass = mainActivity,
    name = "onCreateOptionsMenu",
    returnType = "Z",
    parameters = listOf("Landroid/view/Menu;"),
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    filters = listOf(
        methodCall(
            definingClass = "Landroid/view/MenuInflater;",
            name = "inflate",
        ),
    ),
)

private fun org.w3c.dom.Document.findViewByAndroidId(id: String): org.w3c.dom.Element {
    val elements = getElementsByTagName("*")
    for (index in 0 until elements.length) {
        val element = elements.item(index) as? org.w3c.dom.Element ?: continue
        if (element.getAttribute("android:id") == "@+id/$id" ||
            element.getAttribute("android:id") == "@id/$id"
        ) {
            return element
        }
    }

    throw IllegalStateException("Required ad container @id/$id was not found.")
}
