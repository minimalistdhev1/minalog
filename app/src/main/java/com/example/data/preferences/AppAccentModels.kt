package com.example.data.preferences

enum class AppAccentPreset(
  val label: String,
  val primaryLightArgb: Int,
  val primaryDarkArgb: Int,
) {
  FOREST_GREEN("Forest Green", 0xFF2B4034.toInt(), 0xFFA6C9B4.toInt()),
  LATTE("Latte", 0xFF7B5B45.toInt(), 0xFFD9BEA8.toInt()),
  COFFEE_BROWN("Coffee Brown", 0xFF5C3A24.toInt(), 0xFFC89B7B.toInt()),
  EMERALD_GREEN("Emerald Green", 0xFF0E6B4E.toInt(), 0xFF6ED6AE.toInt()),
  SAGE_GREEN("Sage Green", 0xFF56735C.toInt(), 0xFFADC9B2.toInt()),
  SOFT_BLUE("Soft Blue", 0xFF2563C9.toInt(), 0xFF8AB8FA.toInt()),
  WARM_BEIGE("Warm Beige", 0xFF8D7459.toInt(), 0xFFE3CDAE.toInt()),
  ROSE("Rose", 0xFF9C4E62.toInt(), 0xFFEDB1BF.toInt()),
  BURGUNDY("Burgundy", 0xFF732638.toInt(), 0xFFE097A7.toInt()),
  SLATE_INDIGO("Slate Indigo", 0xFF3D4E91.toInt(), 0xFFADBDF6.toInt()),
  TERRACOTTA("Terracotta", 0xFFA05136.toInt(), 0xFFE8A98E.toInt()),
  CUSTOM("Custom", 0xFF2B4034.toInt(), 0xFFA6C9B4.toInt());

  companion object {
    val randomizablePresets: List<AppAccentPreset> =
      entries.filter { it != CUSTOM }

    fun fromStoredName(raw: String?): AppAccentPreset =
      entries.firstOrNull { it.name == raw } ?: FOREST_GREEN
  }
}
