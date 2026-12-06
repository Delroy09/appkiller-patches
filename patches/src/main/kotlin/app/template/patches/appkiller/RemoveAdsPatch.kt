package app.template.patches.appkiller

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.template.patches.shared.Constants.COMPATIBILITY_APP_KILLER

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
    description = "Disables App Killer ad initialization, loading, and display.",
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
            ba0InterstitialLoaderFingerprint,
            ca0InterstitialLoaderFingerprint,
            da0InterstitialLoaderFingerprint,
            ea0InterstitialLoaderFingerprint,
            fa0InterstitialLoaderFingerprint,
        ).forEach { fingerprint ->
            fingerprint.method.addInstructions(0, "return-void")
        }

        listOf(
            mainInterstitialDisplayFingerprint,
            activityInterstitialDisplayFingerprint,
        ).forEach { fingerprint ->
            fingerprint.method.addInstructions(
                0,
                """
                    const/4 v0, 0x0
                    invoke-interface {p2, v0}, Ldefpackage/t4;->a(Z)V
                    return-void
                """.trimIndent(),
            )
        }
    }
}

private val mobileAdsInitializeFingerprint = Fingerprint(
    definingClass = "Lcom/google/android/gms/ads/MobileAds;",
    name = "initialize",
    returnType = "V",
    parameters = listOf("Landroid/content/Context;"),
    isStatic = true,
)

private val mobileAdsInitializeWithCallbackFingerprint = Fingerprint(
    definingClass = "Lcom/google/android/gms/ads/MobileAds;",
    name = "initialize",
    returnType = "V",
    parameters = listOf(
        "Landroid/content/Context;",
        "Lcom/google/android/gms/ads/initialization/OnInitializationCompleteListener;",
    ),
    isStatic = true,
)

private val bannerAndNativeAdLoaderFingerprint = Fingerprint(
    definingClass = "Ldefpackage/ql;",
    name = "g",
    returnType = "V",
    parameters = listOf(
        "Landroid/app/Activity;",
        "Landroid/widget/FrameLayout;",
        "Ljava/lang/String;",
        "Ldefpackage/ir0;",
    ),
    isStatic = true,
)

private val nativeAdRequestFingerprint = Fingerprint(
    definingClass = "Ldefpackage/bo1;",
    name = "a",
    returnType = "V",
    parameters = emptyList(),
    isStatic = false,
)

private val ba0InterstitialLoaderFingerprint = Fingerprint(
    definingClass = "Ldefpackage/ba0;",
    name = "c",
    returnType = "V",
    parameters = emptyList(),
    isStatic = false,
)

private val ca0InterstitialLoaderFingerprint = Fingerprint(
    definingClass = "Ldefpackage/ca0;",
    name = "c",
    returnType = "V",
    parameters = emptyList(),
    isStatic = false,
)

private val da0InterstitialLoaderFingerprint = Fingerprint(
    definingClass = "Ldefpackage/da0;",
    name = "c",
    returnType = "V",
    parameters = emptyList(),
    isStatic = false,
)

private val ea0InterstitialLoaderFingerprint = Fingerprint(
    definingClass = "Ldefpackage/ea0;",
    name = "b",
    returnType = "V",
    parameters = emptyList(),
    isStatic = false,
)

private val fa0InterstitialLoaderFingerprint = Fingerprint(
    definingClass = "Ldefpackage/fa0;",
    name = "b",
    returnType = "V",
    parameters = emptyList(),
    isStatic = false,
)

private val mainInterstitialDisplayFingerprint = Fingerprint(
    definingClass = "Ldefpackage/ql;",
    name = "a",
    returnType = "V",
    parameters = listOf(
        "Lcom/killapps/closeapps/closerunningapps/main/BaseA;",
        "Ldefpackage/t4;",
    ),
    isStatic = false,
)

private val activityInterstitialDisplayFingerprint = Fingerprint(
    definingClass = "Ldefpackage/ql;",
    name = "b",
    returnType = "V",
    parameters = listOf("Landroid/app/Activity;", "Ldefpackage/t4;"),
    isStatic = false,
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
