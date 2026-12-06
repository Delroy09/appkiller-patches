package app.template.patches.appkiller

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.ResourcePatchContext
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.patch.stringOption
import app.template.patches.shared.Constants.COMPATIBILITY_APP_KILLER
import org.w3c.dom.Document
import org.w3c.dom.Element

private val darkModeLayouts = listOf(
    "activity_home.xml",
    "activity_help_intro.xml",
    "activity_launcher.xml",
    "activity_close_running_apps.xml",
    "activity_app_manager.xml",
    "activity_app_info.xml",
    "activity_white_list.xml",
    "activity_result.xml",
    "mainlayout.xml",
    "adapter_app_manager.xml",
    "dialog_clean_phone.xml",
    "dialog_loading.xml",
    "dialog_permission.xml",
    "dialog_pro.xml",
    "dialog_rate_us_guide.xml",
    "view_filter_menu.xml",
    "view_help.xml",
    "view_title.xml",
    "view_admob_ad_unified1.xml",
    "view_admob_ad_unified_big.xml",
)

@Suppress("unused")
val darkModePatch = resourcePatch(
    name = "Dark mode & Material You",
    description = "Applies a dark theme with dynamic Android 12+ colors or AMOLED surfaces.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_APP_KILLER)

    val themeMode by stringOption(
        key = "themeMode",
        default = "material_you",
        values = mapOf(
            "Material You (Dynamic)" to "material_you",
            "AMOLED Dark" to "amoled",
        ),
        title = "Theme mode",
        description = "Choose wallpaper-based Material You colors or a pure black AMOLED theme.",
        required = true,
    )

    execute {
        val selectedTheme = themeMode
            ?: throw PatchException("The themeMode option must have a value.")
        if (selectedTheme != "material_you" && selectedTheme != "amoled") {
            throw PatchException("Unsupported themeMode option: $selectedTheme")
        }

        val amoled = selectedTheme == "amoled"
        val baseColors = mapOf(
            "dark_surface" to if (amoled) "#000000" else "#121212",
            "dark_surface_elevated" to "#121212",
            "text_primary" to "#F5F5F5",
            "text_secondary" to "#BDBDBD",
            "text_black" to "#F5F5F5",
        )
        val android12Colors = if (amoled) {
            mapOf(
                "dark_surface" to "#000000",
                "dark_surface_elevated" to "#121212",
                "text_primary" to "#F5F5F5",
                "text_secondary" to "#BDBDBD",
                "colorPrimary" to "#0CC080",
                "colorPrimaryDark" to "#0D9461",
                "colorAccent" to "#EB6156",
            )
        } else {
            mapOf(
                "dark_surface" to "@android:color/system_neutral1_900",
                "dark_surface_elevated" to "@android:color/system_neutral1_800",
                "text_primary" to "@android:color/system_neutral1_100",
                "text_secondary" to "@android:color/system_neutral1_300",
                "colorPrimary" to "@android:color/system_accent1_200",
                "colorPrimaryDark" to "@android:color/system_accent1_700",
                "colorAccent" to "@android:color/system_accent1_200",
            )
        }

        updateColors("res/values/colors.xml", baseColors)
        updateColors("res/values-v31/colors.xml", android12Colors)
        updateAppTheme("res/values/styles.xml")
        updateAppTheme("res/values-v31/styles.xml")

        darkModeLayouts.forEach { filename ->
            document("res/layout/$filename").use { layout ->
                if (filename == "activity_launcher.xml") {
                    layout.documentElement.setAttribute("android:background", "@color/dark_surface")
                }
                layout.replaceLightColors()
            }
        }
    }
}

private fun ResourcePatchContext.updateColors(path: String, colors: Map<String, String>) {
    ensureValuesFile(path)
    document(path).use { values ->
        colors.forEach { (name, value) ->
            values.upsertValue("color", name, value)
        }
    }
}

private fun ResourcePatchContext.updateAppTheme(path: String) {
    ensureValuesFile(path)
    document(path).use { values ->
        var appTheme = values.findNamedElement("style", "AppTheme")
        if (appTheme == null) {
            appTheme = values.createElement("style").apply {
                setAttribute("name", "AppTheme")
                values.documentElement.appendChild(this)
            }
        }

        appTheme.setAttribute("parent", "@style/Theme.AppCompat")
        mapOf(
            "android:windowBackground" to "@color/dark_surface",
            "android:colorBackground" to "@color/dark_surface",
            "android:background" to "@color/transparent",
            "android:textColorPrimary" to "@color/text_primary",
            "android:textColorSecondary" to "@color/text_secondary",
            "colorAccent" to "@color/colorAccent",
            "colorControlNormal" to "@color/colorPrimary",
            "colorPrimary" to "@color/colorPrimary",
            "colorPrimaryDark" to "@color/colorPrimaryDark",
            "windowActionBar" to "false",
            "windowNoTitle" to "true",
        ).forEach { (name, value) ->
            appTheme.upsertStyleItem(name, value)
        }
    }
}

private fun ResourcePatchContext.ensureValuesFile(path: String) {
    if (listDecodableFiles(path).none { it == path }) {
        get(path, copy = false).writeText(
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources />",
        )
    }
}

private fun Document.upsertValue(tagName: String, name: String, value: String) {
    val item = findNamedElement(tagName, name)
        ?: createElement(tagName).apply {
            setAttribute("name", name)
            documentElement.appendChild(this)
        }
    item.textContent = value
}

private fun Document.findNamedElement(tagName: String, name: String): Element? {
    val elements = getElementsByTagName(tagName)
    for (index in 0 until elements.length) {
        val element = elements.item(index) as? Element ?: continue
        if (element.getAttribute("name") == name) return element
    }
    return null
}

private fun Element.upsertStyleItem(name: String, value: String) {
    val items = getElementsByTagName("item")
    for (index in 0 until items.length) {
        val item = items.item(index) as? Element ?: continue
        if (item.getAttribute("name") == name) {
            item.textContent = value
            return
        }
    }

    ownerDocument.createElement("item").also { item ->
        item.setAttribute("name", name)
        item.textContent = value
        appendChild(item)
    }
}

private fun Document.replaceLightColors() {
    val elements = getElementsByTagName("*")
    for (index in 0 until elements.length) {
        val element = elements.item(index) as? Element ?: continue
        val attributes = element.attributes
        for (attributeIndex in 0 until attributes.length) {
            val attribute = attributes.item(attributeIndex)
            val value = attribute.nodeValue ?: continue
            val name = attribute.nodeName

            if (value.equals("@color/text_black", ignoreCase = true) ||
                (name.contains("textColor", ignoreCase = true) &&
                    value.equals("#242424", ignoreCase = true))
            ) {
                element.setAttribute(name, "@color/text_primary")
            } else if (value.isWhiteColor()) {
                element.setAttribute(name, name.darkColorForAttribute())
            }
        }
    }
}

private fun String.isWhiteColor() = equals("@color/white", ignoreCase = true) ||
    equals("@android:color/white", ignoreCase = true) ||
    equals("#fff", ignoreCase = true) ||
    equals("#ffffff", ignoreCase = true) ||
    equals("#ffffffff", ignoreCase = true)

private fun String.darkColorForAttribute(): String = when {
    contains("textColor", ignoreCase = true) -> "@color/text_primary"
    contains("tint", ignoreCase = true) -> "@color/colorPrimary"
    equals("app:cardBackgroundColor", ignoreCase = true) -> "@color/dark_surface_elevated"
    else -> "@color/dark_surface"
}
