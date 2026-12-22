package com.example.ui.covers

import com.example.ui.util.LocalImageStorageHelper

enum class CuratedCoverCategory(
  val label: String,
  val swatchArgb: Int,
) {
  BLUE("Blue", 0xFF4F6B8E.toInt()),
  GREEN("Green", 0xFF4E6B52.toInt()),
  PINK("Pink", 0xFFD09C98.toInt()),
  PURPLE("Purple", 0xFF968CAE.toInt()),
  RED_BURGUNDY("Red & Burgundy", 0xFF7D3439.toInt()),
  BROWN_COFFEE("Brown & Coffee", 0xFF7A523B.toInt()),
  BEIGE_CREAM("Beige & Cream", 0xFFD4C1AA.toInt()),
  GREY("Grey", 0xFF7A8087.toInt()),
  BLACK("Black", 0xFF2E3033.toInt()),
  WHITE("White", 0xFFF4F3EF.toInt()),
  MULTICOLOUR("Multicolour", 0xFFC59876.toInt()),
}

data class CuratedCoverItem(
  val id: String,
  val title: String,
  val category: CuratedCoverCategory,
  val collectionNumber: Int,
  val assetRelativePath: String,
  val suggestedSpineColorArgb: Int,
) {
  val assetUri: String
    get() = "${LocalImageStorageHelper.ASSET_URI_PREFIX}$assetRelativePath"
}

/**
 * Curated offline library of 48 extracted stationery notebook covers across 4 artwork collections
 * stored under `app/src/main/assets/curated_covers/`.
 */
object CuratedCoverCatalog {

  val covers: List<CuratedCoverItem> =
    listOf(
      // Collection 1 (12 covers)
      CuratedCoverItem(
        id = "cover_1_1_1",
        title = "Woven Linen Emblem",
        category = CuratedCoverCategory.BEIGE_CREAM,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_1_1.webp",
        suggestedSpineColorArgb = 0xFFA49583.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_1_2",
        title = "Forest Grid",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_1_2.webp",
        suggestedSpineColorArgb = 0xFF2F423B.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_1_3",
        title = "Periwinkle Botanical",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_1_3.webp",
        suggestedSpineColorArgb = 0xFF7D89A6.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_1_4",
        title = "Espresso Ribbed",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_1_4.webp",
        suggestedSpineColorArgb = 0xFF473128.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_1_5",
        title = "Blush Rose Toile",
        category = CuratedCoverCategory.PINK,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_1_5.webp",
        suggestedSpineColorArgb = 0xFFB8968D.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_1_6",
        title = "Slate Ripple",
        category = CuratedCoverCategory.GREY,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_1_6.webp",
        suggestedSpineColorArgb = 0xFF6B737C.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_2_1",
        title = "Warm Sand Arch",
        category = CuratedCoverCategory.BEIGE_CREAM,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_2_1.webp",
        suggestedSpineColorArgb = 0xFFB69879.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_2_2",
        title = "Indigo Relief",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_2_2.webp",
        suggestedSpineColorArgb = 0xFF283548.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_2_3",
        title = "Sage Daisy",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_2_3.webp",
        suggestedSpineColorArgb = 0xFF818B70.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_2_4",
        title = "Charcoal Architectural",
        category = CuratedCoverCategory.BLACK,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_2_4.webp",
        suggestedSpineColorArgb = 0xFF2A2B2D.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_2_5",
        title = "Caramel Foliage",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_2_5.webp",
        suggestedSpineColorArgb = 0xFFAA7C4E.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_1_2_6",
        title = "Ice Blue Frame",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 1,
        assetRelativePath = "curated_covers/cover_1_2_6.webp",
        suggestedSpineColorArgb = 0xFF7D8E95.toInt(),
      ),

      // Collection 2 (12 covers)
      CuratedCoverItem(
        id = "cover_2_1_1",
        title = "Classic Oatmeal",
        category = CuratedCoverCategory.BEIGE_CREAM,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_1_1.webp",
        suggestedSpineColorArgb = 0xFFA28F77.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_1_2",
        title = "Hunter Gold Geometry",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_1_2.webp",
        suggestedSpineColorArgb = 0xFF33493B.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_1_3",
        title = "Wildflower Meadow",
        category = CuratedCoverCategory.PINK,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_1_3.webp",
        suggestedSpineColorArgb = 0xFFB88F87.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_1_4",
        title = "Terracotta Contours",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_1_4.webp",
        suggestedSpineColorArgb = 0xFF7D4832.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_1_5",
        title = "Pastel Abstract",
        category = CuratedCoverCategory.MULTICOLOUR,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_1_5.webp",
        suggestedSpineColorArgb = 0xFF9C899A.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_1_6",
        title = "Celestial Compass",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_1_6.webp",
        suggestedSpineColorArgb = 0xFF313F58.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_2_1",
        title = "Olive Branch",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_2_1.webp",
        suggestedSpineColorArgb = 0xFF657253.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_2_2",
        title = "Slate Copper Grid",
        category = CuratedCoverCategory.GREY,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_2_2.webp",
        suggestedSpineColorArgb = 0xFF424347.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_2_3",
        title = "Blush Blossom",
        category = CuratedCoverCategory.PINK,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_2_3.webp",
        suggestedSpineColorArgb = 0xFFB89490.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_2_4",
        title = "Ochre Doorway",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_2_4.webp",
        suggestedSpineColorArgb = 0xFFA2743F.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_2_5",
        title = "Dark Taupe Band",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_2_5.webp",
        suggestedSpineColorArgb = 0xFF463E36.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_2_2_6",
        title = "Horizon Blue",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 2,
        assetRelativePath = "curated_covers/cover_2_2_6.webp",
        suggestedSpineColorArgb = 0xFF566B7F.toInt(),
      ),

      // Collection 3 (12 covers)
      CuratedCoverItem(
        id = "cover_3_1_1",
        title = "Minimalist Sand",
        category = CuratedCoverCategory.BEIGE_CREAM,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_1_1.webp",
        suggestedSpineColorArgb = 0xFFA68868.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_1_2",
        title = "Forest Architectural",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_1_2.webp",
        suggestedSpineColorArgb = 0xFF2D4337.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_1_3",
        title = "Lavender Botanical",
        category = CuratedCoverCategory.PURPLE,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_1_3.webp",
        suggestedSpineColorArgb = 0xFF887A88.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_1_4",
        title = "Chestnut Valley",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_1_4.webp",
        suggestedSpineColorArgb = 0xFF6E3F2F.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_1_5",
        title = "Crimson Vine",
        category = CuratedCoverCategory.RED_BURGUNDY,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_1_5.webp",
        suggestedSpineColorArgb = 0xFF8B4C49.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_1_6",
        title = "Night Constellation",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_1_6.webp",
        suggestedSpineColorArgb = 0xFF2A384D.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_2_1",
        title = "Speckled Stone",
        category = CuratedCoverCategory.BEIGE_CREAM,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_2_1.webp",
        suggestedSpineColorArgb = 0xFFA49784.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_2_2",
        title = "Deep Teal Grid",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_2_2.webp",
        suggestedSpineColorArgb = 0xFF314047.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_2_3",
        title = "Fern Relief",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_2_3.webp",
        suggestedSpineColorArgb = 0xFF61664E.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_2_4",
        title = "Burgundy Art Deco",
        category = CuratedCoverCategory.RED_BURGUNDY,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_2_4.webp",
        suggestedSpineColorArgb = 0xFF5E2528.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_2_5",
        title = "Ochre Modernist",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_2_5.webp",
        suggestedSpineColorArgb = 0xFFA26F3D.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_3_2_6",
        title = "Powder Blue Botanical",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 3,
        assetRelativePath = "curated_covers/cover_3_2_6.webp",
        suggestedSpineColorArgb = 0xFF697A87.toInt(),
      ),

      // Collection 4 (12 covers)
      CuratedCoverItem(
        id = "cover_4_1_1",
        title = "Linen Band",
        category = CuratedCoverCategory.BEIGE_CREAM,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_1_1.webp",
        suggestedSpineColorArgb = 0xFFA38F78.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_1_2",
        title = "Golden Foliage",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_1_2.webp",
        suggestedSpineColorArgb = 0xFF42503D.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_1_3",
        title = "Lilac Arches",
        category = CuratedCoverCategory.PURPLE,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_1_3.webp",
        suggestedSpineColorArgb = 0xFF88839E.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_1_4",
        title = "Chestnut Saddle",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_1_4.webp",
        suggestedSpineColorArgb = 0xFF673B2C.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_1_5",
        title = "Rosewood Floral",
        category = CuratedCoverCategory.PINK,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_1_5.webp",
        suggestedSpineColorArgb = 0xFF9F7A77.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_1_6",
        title = "Navy Trellis",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_1_6.webp",
        suggestedSpineColorArgb = 0xFF334154.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_2_1",
        title = "Sage Curve",
        category = CuratedCoverCategory.GREEN,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_2_1.webp",
        suggestedSpineColorArgb = 0xFF646850.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_2_2",
        title = "Blush Waves",
        category = CuratedCoverCategory.PINK,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_2_2.webp",
        suggestedSpineColorArgb = 0xFFB89288.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_2_3",
        title = "Charcoal Plaid",
        category = CuratedCoverCategory.BLACK,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_2_3.webp",
        suggestedSpineColorArgb = 0xFF36373A.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_2_4",
        title = "Harvest Wheat",
        category = CuratedCoverCategory.BROWN_COFFEE,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_2_4.webp",
        suggestedSpineColorArgb = 0xFF9F6E3A.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_2_5",
        title = "Slate Blue Leaves",
        category = CuratedCoverCategory.BLUE,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_2_5.webp",
        suggestedSpineColorArgb = 0xFF556679.toInt(),
      ),
      CuratedCoverItem(
        id = "cover_4_2_6",
        title = "Warm Terrazzo",
        category = CuratedCoverCategory.MULTICOLOUR,
        collectionNumber = 4,
        assetRelativePath = "curated_covers/cover_4_2_6.webp",
        suggestedSpineColorArgb = 0xFFAC9885.toInt(),
      ),
    )

  val nonEmptyCategories: List<CuratedCoverCategory> =
    CuratedCoverCategory.entries.filter { cat -> covers.any { it.category == cat } }

  fun coversForCategory(category: CuratedCoverCategory?): List<CuratedCoverItem> =
    if (category == null) covers else covers.filter { it.category == category }

  fun countForCategory(category: CuratedCoverCategory?): Int =
    if (category == null) covers.size else covers.count { it.category == category }

  fun findByPath(path: String?): CuratedCoverItem? {
    if (path.isNullOrBlank()) return null
    return covers.firstOrNull { it.assetUri == path || it.assetRelativePath == path }
  }
}
