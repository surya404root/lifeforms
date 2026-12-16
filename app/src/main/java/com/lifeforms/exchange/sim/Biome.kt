package com.lifeforms.exchange.sim

enum class TreeStyle { ROUND, CONIFER, PALM, CACTUS, MUSHROOM }

/** Biome parameters. Colours are packed sRGB 0xRRGGBB. */
enum class Biome(
    val label: String, val blurb: String,
    val baseTemp: Float, val humidity: Float, val seaY: Float, val relief: Float, val flora: Float,
    val trees: TreeStyle,
    val grass: Int, val grassDry: Int, val sand: Int, val rock: Int, val peak: Int,
    val water: Int, val deep: Int, val horizon: Int, val zenith: Int,
    val foliage: Int, val trunk: Int, val accent: Int
) {
    VERDANT_BASIN("Verdant Basin", "Temperate meadows, clear lakes and gentle hills.", 18f, 0.55f, 0.10f, 0.55f, 0.85f, TreeStyle.ROUND,
        0x4F9A3A, 0x9BAA52, 0xD9C79A, 0x7B756B, 0xE8EEF0, 0x2FA6B8, 0x0B3D5B, 0xBFD9E6, 0x2F6FB5, 0x3F8F32, 0x6B4A2F, 0xFFD166),
    EMERALD_CANOPY("Emerald Canopy", "Hot, humid jungle where growth never stops.", 30f, 0.90f, 0.30f, 0.60f, 1.00f, TreeStyle.ROUND,
        0x2E8B3A, 0x7FA03A, 0xCDBB8C, 0x5F5A50, 0xCFE0D8, 0x1FA39A, 0x07404A, 0xA8D8C8, 0x1F6D8F, 0x1F7A2E, 0x5A3E28, 0xFF6F91),
    AMBER_DUNES("Amber Dunes", "Arid sand seas with scarce, precious oases.", 38f, 0.10f, -1.10f, 0.35f, 0.45f, TreeStyle.CACTUS,
        0xA8A04A, 0xD0A85A, 0xE3B873, 0x9A6B45, 0xF3DDB0, 0x35B5B0, 0x0E4A5C, 0xF2C89A, 0x3E7CB8, 0x6E9A3E, 0x7A5A35, 0xFF9F43),
    FROST_REACH("Frost Reach", "Cold tundra and glassy meltwater.", -5f, 0.40f, -0.20f, 0.70f, 0.55f, TreeStyle.CONIFER,
        0x6C8F6A, 0x9AA58A, 0xC9D3D6, 0x6F7A85, 0xF4F9FF, 0x5FB6D6, 0x15486B, 0xCFE3F2, 0x4A7FB8, 0x2F6B4A, 0x4D3A2B, 0x9AD1FF),
    MIRE_LOWLANDS("Mire Lowlands", "Shallow wetlands, soft ground and mist.", 20f, 0.85f, 0.55f, 0.30f, 0.90f, TreeStyle.ROUND,
        0x4A7F3A, 0x6F8A3A, 0x9C8C62, 0x5E5A48, 0xC8D0C0, 0x3E8F7A, 0x143F3F, 0xB5CCBF, 0x4A7A96, 0x3A6E2E, 0x4A3A28, 0xC7F464),
    EMBER_HIGHLANDS("Ember Highlands", "Volcanic ridges, ash plains and rising heat.", 32f, 0.25f, -0.70f, 1.00f, 0.50f, TreeStyle.CONIFER,
        0x5C5A3A, 0x8A6A3A, 0x4A4440, 0x3A3532, 0xB8AFA6, 0x3AA0A8, 0x103C4A, 0xE0A98A, 0x5A5A9A, 0x5A6A32, 0x3A2A22, 0xFF6B35),
    AZURE_ATOLLS("Azure Atolls", "A warm archipelago of bright shallows.", 27f, 0.70f, 0.85f, 0.40f, 0.75f, TreeStyle.PALM,
        0x56A83F, 0xB6B25A, 0xF0DFB0, 0x8A8378, 0xF4F4EA, 0x28C0C8, 0x0A5C7A, 0xBFE6EE, 0x2A82C8, 0x3F9F3A, 0x8A6A45, 0xFF8A5B),
    VIOLET_BLOOM("Violet Bloom", "Alien flora under a lilac sky.", 14f, 0.60f, 0.15f, 0.60f, 0.90f, TreeStyle.MUSHROOM,
        0x7A4FA8, 0xB080C0, 0xC8B4D0, 0x6A5A80, 0xF0E8FF, 0x4FA0D8, 0x1A2F6A, 0xE0C8F0, 0x5A4AB0, 0x8A5CC8, 0x6A5A70, 0xFF7AE0);

    companion object {
        fun parse(name: String): Biome? = values().firstOrNull { it.name == name }
    }
}
