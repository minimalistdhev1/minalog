package com.example.data.local

import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

data class InspireMeShuffleState(
  val remainingIds: List<String> = emptyList(),
  val shownInCycleIds: List<String> = emptyList(),
  val lastDisplayedId: String? = null,
) {
  fun encodeToJson(): String =
    JSONObject()
      .apply {
        put("remainingIds", JSONArray(remainingIds))
        put("shownInCycleIds", JSONArray(shownInCycleIds))
        if (lastDisplayedId != null) {
          put("lastDisplayedId", lastDisplayedId)
        }
      }
      .toString()

  companion object {
    fun decodeFromJson(raw: String?): InspireMeShuffleState {
      if (raw.isNullOrBlank()) return InspireMeShuffleState()
      return try {
        val obj = JSONObject(raw)
        val remaining = decodeStringArray(obj.optJSONArray("remainingIds"))
        val shown = decodeStringArray(obj.optJSONArray("shownInCycleIds"))
        val last =
          if (obj.has("lastDisplayedId") && !obj.isNull("lastDisplayedId")) {
            obj.optString("lastDisplayedId").takeIf { it.isNotBlank() }
          } else {
            null
          }
        InspireMeShuffleState(
          remainingIds = remaining,
          shownInCycleIds = shown,
          lastDisplayedId = last,
        )
      } catch (_: Throwable) {
        InspireMeShuffleState()
      }
    }

    private fun decodeStringArray(array: JSONArray?): List<String> {
      if (array == null) return emptyList()
      return buildList(array.length()) {
        for (index in 0 until array.length()) {
          val value = array.optString(index)
          if (value.isNotBlank()) add(value)
        }
      }
    }
  }
}

data class InspireMeDrawResult(
  val affirmation: BuiltInAffirmation,
  val nextState: InspireMeShuffleState,
  val startedNewCycle: Boolean,
)

/**
 * Offline shuffle-bag selector for Inspire Me built-in affirmations.
 *
 * Guarantees:
 * - Every enabled built-in affirmation is shown once before the cycle reshuffles.
 * - Never repeats the immediately previous affirmation, including across cycle boundaries.
 * - Reconciles stored bags safely when affirmations are added, removed, or disabled.
 */
object InspireMeShuffleBag {

  fun reconcile(
    catalog: List<BuiltInAffirmation>,
    state: InspireMeShuffleState,
    random: Random = Random.Default,
  ): InspireMeShuffleState {
    val activeEntries = catalog.filter { it.enabled && it.id.isNotBlank() && it.text.isNotBlank() }
    if (activeEntries.isEmpty()) {
      return InspireMeShuffleState()
    }
    val activeIds = activeEntries.map { it.id }
    val activeIdSet = activeIds.toSet()

    val cleanShown = state.shownInCycleIds.filter { it in activeIdSet }.distinct()
    val cleanShownSet = cleanShown.toSet()
    val cleanRemaining =
      state.remainingIds.filter { it in activeIdSet && it !in cleanShownSet }.distinct().toMutableList()

    if (cleanRemaining.isNotEmpty() || cleanShown.isNotEmpty()) {
      val known = cleanRemaining.toSet() + cleanShownSet
      val newlyAdded = activeIds.filter { it !in known }.shuffled(random)
      for (newId in newlyAdded) {
        val insertIndex = random.nextInt(cleanRemaining.size + 1)
        cleanRemaining.add(insertIndex, newId)
      }
    }

    val cleanLast = state.lastDisplayedId?.takeIf { it in activeIdSet }
    return InspireMeShuffleState(
      remainingIds = cleanRemaining,
      shownInCycleIds = cleanShown,
      lastDisplayedId = cleanLast,
    )
  }

  fun drawNext(
    catalog: List<BuiltInAffirmation>,
    state: InspireMeShuffleState,
    random: Random = Random.Default,
  ): InspireMeDrawResult? {
    val activeEntries = catalog.filter { it.enabled && it.id.isNotBlank() && it.text.isNotBlank() }
    if (activeEntries.isEmpty()) return null
    val activeById = activeEntries.associateBy { it.id }

    if (activeEntries.size == 1) {
      val only = activeEntries.first()
      return InspireMeDrawResult(
        affirmation = only,
        nextState =
          InspireMeShuffleState(
            remainingIds = emptyList(),
            shownInCycleIds = listOf(only.id),
            lastDisplayedId = only.id,
          ),
        startedNewCycle = true,
      )
    }

    val reconciled = reconcile(catalog = activeEntries, state = state, random = random)
    val previousLastId = state.lastDisplayedId
    val remaining = reconciled.remainingIds.toMutableList()
    val shown = reconciled.shownInCycleIds.toMutableList()

    var startedNewCycle = false
    if (remaining.isEmpty()) {
      startedNewCycle = true
      shown.clear()
      remaining.addAll(buildFreshShuffledBag(activeById.keys.toList(), previousLastId, random))
    } else if (remaining.first() == previousLastId) {
      val altIdx = remaining.indexOfFirst { it != previousLastId }
      if (altIdx > 0) {
        val temp = remaining[0]
        remaining[0] = remaining[altIdx]
        remaining[altIdx] = temp
      } else {
        startedNewCycle = true
        shown.clear()
        remaining.clear()
        remaining.addAll(buildFreshShuffledBag(activeById.keys.toList(), previousLastId, random))
      }
    }

    val pickedId = remaining.removeAt(0)
    shown.add(pickedId)
    val pickedAffirmation = activeById.getValue(pickedId)

    return InspireMeDrawResult(
      affirmation = pickedAffirmation,
      nextState =
        InspireMeShuffleState(
          remainingIds = remaining,
          shownInCycleIds = shown,
          lastDisplayedId = pickedId,
        ),
      startedNewCycle = startedNewCycle,
    )
  }

  private fun buildFreshShuffledBag(
    activeIds: List<String>,
    avoidFirstId: String?,
    random: Random,
  ): List<String> {
    val shuffled = activeIds.shuffled(random).toMutableList()
    if (shuffled.size > 1 && avoidFirstId != null && shuffled.first() == avoidFirstId) {
      val swapIndex = 1 + random.nextInt(shuffled.size - 1)
      val first = shuffled[0]
      shuffled[0] = shuffled[swapIndex]
      shuffled[swapIndex] = first
    }
    return shuffled
  }
}
