package com.example.data.preferences

enum class BindingMode(val label: String) {
  AUTO("Auto"),
  MANUAL("Manual"),
  RANDOM("Random");

  companion object {
    fun fromStoredName(raw: String?): BindingMode =
      entries.firstOrNull { it.name == raw } ?: AUTO
  }
}

data class NotebookBindingConfig(
  val enabled: Boolean = true,
  val mode: BindingMode = BindingMode.AUTO,
  val colorArgb: Int = DEFAULT_BINDING_COLOR_ARGB,
) {
  companion object {
    /** Classic coated white twin-loop wire matching the physical stationery reference. */
    const val DEFAULT_BINDING_COLOR_ARGB: Int = 0xFFF4F4F5.toInt()
  }
}
