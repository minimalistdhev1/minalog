package com.example.data.preferences

enum class ThemeMode(val label: String, val description: String) {
  LIGHT("Light", "Clean bright surface with crisp dark text"),
  DARK("Dark", "Comfortable dark grey nighttime look"),
  BLACK("AMOLED Black", "Pure #000000 black for OLED displays"),
  TRANSPARENT("No Background", "Use your own offline wallpaper with frosted cards"),
  FOLLOW_SYSTEM("Follow System", "Automatically match your Android Light or Dark setting"),
  PAPER_WHITE("Paper-White", "Warm natural diary paper for gentle long reading"),
}
