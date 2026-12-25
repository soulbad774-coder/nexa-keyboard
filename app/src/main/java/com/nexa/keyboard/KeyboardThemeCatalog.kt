package com.nexa.keyboard

import android.graphics.Color

/** Forty built-in coordinated palettes for the keyboard surface and keys. */
object KeyboardThemeCatalog {
    data class Palette(
        val background: Int,
        val key: Int,
        val specialKey: Int,
        val accent: Int,
        val text: Int,
        val dark: Boolean
    )

    private data class Seed(val name: String, val hue: Float, val saturation: Float, val dark: Boolean)

    private val seeds = listOf(
        Seed("Light", 220f, .08f, false),
        Seed("Dark", 220f, .18f, true),
        Seed("AMOLED", 225f, .12f, true),
        Seed("Ocean", 198f, .30f, false),
        Seed("iOS", 225f, .12f, false),
        Seed("Mint", 158f, .28f, false),
        Seed("Lavender", 265f, .25f, false),
        Seed("Sunset", 20f, .35f, false),
        Seed("Neon Cyan", 188f, .85f, true),
        Seed("Neon Purple", 275f, .82f, true),
        Seed("Neon Pink", 330f, .82f, true),
        Seed("Neon Green", 130f, .80f, true),
        Seed("Cyberpunk", 300f, .75f, true),
        Seed("Aurora", 165f, .55f, true),
        Seed("Midnight Blue", 225f, .55f, true),
        Seed("Rose Gold", 345f, .25f, false),
        Seed("Cherry", 350f, .55f, false),
        Seed("Forest", 135f, .38f, true),
        Seed("Sage", 110f, .20f, false),
        Seed("Sand", 38f, .30f, false),
        Seed("Mocha", 25f, .28f, true),
        Seed("Graphite", 215f, .08f, true),
        Seed("Arctic", 195f, .22f, false),
        Seed("Glacier", 185f, .38f, false),
        Seed("Solar", 48f, .72f, false),
        Seed("Ember", 12f, .70f, true),
        Seed("Ruby", 350f, .68f, true),
        Seed("Sapphire", 220f, .72f, true),
        Seed("Emerald", 145f, .62f, true),
        Seed("Violet", 270f, .62f, true),
        Seed("Orchid", 295f, .42f, false),
        Seed("Coral", 8f, .52f, false),
        Seed("Peach", 25f, .40f, false),
        Seed("Lemon", 55f, .62f, false),
        Seed("Sky", 205f, .48f, false),
        Seed("Monochrome", 0f, 0f, false),
        Seed("Retro", 42f, .42f, false),
        Seed("Synthwave", 285f, .72f, true),
        Seed("Holographic", 190f, .48f, true),
        Seed("Obsidian", 250f, .20f, true),
        Seed("Crystal Clear Transparent", 205f, .16f, true),
        Seed("Frosted Smoke Glass", 220f, .14f, true),
        Seed("Pastel Glass Mist", 330f, .20f, false),
        Seed("RGB Flow Cyber", 190f, .88f, true),
        Seed("LED Matrix Reactive", 145f, .82f, true),
        Seed("Neon Pulse & Rainbow Wave", 300f, .88f, true),
        Seed("Pink Aura Love", 338f, .36f, false),
        Seed("Cherry Milk Pastel", 345f, .22f, false),
        Seed("Cozy Latte Bear", 28f, .28f, false),
        Seed("Blue Crystal Butterfly", 202f, .34f, false),
        Seed("Pastel Lavender Dream", 270f, .28f, false),
        Seed("Soft White Cloud", 330f, .06f, false),
        Seed("Red Lightning", 2f, .86f, true),
        Seed("Neon Pink Star", 322f, .88f, true),
        Seed("Neon Red Heart Pulse", 355f, .88f, true),
        Seed("Black & Gold Luxury", 42f, .52f, true),
        Seed("True AMOLED", 225f, .12f, true),
        Seed("Clean Light", 220f, .04f, false)
    )

    val names: List<String> get() = seeds.map { it.name } + "Gallery"

    fun palette(name: String): Palette {
        val seed = seeds.firstOrNull { it.name == name } ?: seeds.first()
        val hue = seed.hue
        val sat = seed.saturation
        val dark = seed.dark
        fun color(s: Float, v: Float): Int = Color.HSVToColor(floatArrayOf(hue, s, v))
        val background = when (name) {
            "AMOLED", "Obsidian", "True AMOLED" -> Color.BLACK
            "Crystal Clear Transparent" -> Color.argb(34, 20, 28, 42)
            "Frosted Smoke Glass" -> Color.argb(168, 28, 32, 43)
            "Pastel Glass Mist" -> Color.argb(150, 255, 224, 238)
            else -> color(if (dark) (sat * .42f).coerceAtLeast(.08f) else (sat * .22f).coerceAtLeast(.025f), if (dark) .105f else .94f)
        }
        val key = if (dark) color((sat * .34f).coerceAtLeast(.05f), .22f) else color((sat * .18f).coerceAtLeast(.02f), .995f)
        val special = if (dark) color((sat * .48f).coerceAtLeast(.08f), .32f) else color((sat * .42f).coerceAtLeast(.06f), .80f)
        val accent = color(if (sat < .1f) .68f else .78f, if (dark) .96f else .88f)
        val text = if (dark) Color.rgb(245, 247, 252) else Color.rgb(30, 35, 46)
        return Palette(background, key, special, accent, text, dark)
    }
}
