package com.example.data.local

import kotlin.random.Random

enum class InspirationCategory(val label: String, val badgeLabel: String) {
  AFFIRMATIONS(label = "Affirmations", badgeLabel = "OFFLINE AFFIRMATION"),
  MOTIVATIONAL_NOTES(label = "Motivational Notes", badgeLabel = "MOTIVATIONAL NOTE"),
}

object OfflineAffirmationPrompts {

  val affirmations: List<String> =
    listOf(
      "I move through today at a calm, deliberate pace.",
      "I give myself permission to pause, breathe, and begin again.",
      "Quiet consistency carries me further than rushed perfection.",
      "I trust my own judgement and listen to my intuition.",
      "Today I notice small moments of stillness and warmth.",
      "I release what I cannot control and tend to what is in my hands.",
      "My thoughts deserve space, patience, and honest reflection.",
      "I am allowed to grow gently without comparing my path to anyone else's.",
      "Every small step forward is meaningful progress.",
      "I speak to myself today with the kindness I offer a close friend.",
      "Clarity arrives when I slow down long enough to listen.",
      "I have everything I need within me to meet this day well.",
      "Rest is part of my rhythm, not something I have to earn.",
      "I honour my boundaries and protect my quiet energy.",
      "Even an ordinary day holds room for gratitude and wonder.",
      "I welcome challenges as teachers rather than obstacles.",
      "I let go of yesterday's weight and greet this hour fresh.",
      "My focus belongs to the present moment right in front of me.",
      "I am steady enough to handle uncertainty without losing my centre.",
      "My worth is not measured by how fast I check off a list.",
      "I breathe out tension and make room for curiosity.",
      "I deserve patience while I learn things I have never done before.",
      "Quiet confidence grows every time I keep a small promise to myself.",
      "I choose gentleness over harshness when plans shift.",
      "My voice and my perspective matter in the rooms I walk into.",
      "I can hold both ambition for tomorrow and peace with today.",
      "I am learning to notice what nourishes my mind and keep it close.",
      "Peace begins with the next honest breath I take.",
      "I allow unfinished things to wait while I care for what matters most.",
      "I am resilient, adaptable, and wiser than I was a year ago.",
      "My pace is allowed to match the season of life I am in.",
      "I meet mistakes with honesty instead of shame.",
      "There is strength in asking for clarity and taking time to think.",
      "I carry calm into conversations even when emotions run high.",
      "Every morning offers a clean page I get to write in my own way.",
      "I let joy arrive in simple, unspectacular moments today.",
      "I trust the quiet work happening beneath the surface.",
      "My curiosity is stronger than my hesitation.",
      "I am grounded in who I am, regardless of passing noise.",
      "I celebrate how far I have come, even on days that feel slow.",
      "I give my mind permission to soften and let go of unnecessary worry.",
      "I am capable of turning careful attention into lasting care.",
      "Today I choose presence over pressure.",
      "I welcome growth at the speed of genuine understanding.",
      "My presence brings steadiness to the work I touch today.",
    )

  val motivationalNotes: List<String> =
    listOf(
      "Start before you feel completely ready; clarity follows action far more often than it precedes it.",
      "Ten focused minutes today beats an imaginary perfect hour next week.",
      "You do not need the entire staircase mapped out—just take the next clear step.",
      "Momentum is built out of ordinary days when you still showed up for ten minutes.",
      "Treat resistance as a signpost pointing toward work that genuinely stretches you.",
      "Done and thoughtfully shared teaches you twice as much as endlessly polished in private.",
      "Your future self will quietly thank you for the small discipline you practise right now.",
      "Lower the barrier to starting: open the notebook, write one honest sentence, and let momentum do the rest.",
      "Energy rises once you cross the threshold from planning into doing.",
      "If a task feels heavy, shrink the first step until it feels almost too easy to skip.",
      "Real confidence comes from keeping track of the obstacles you have already outlasted.",
      "Protect your morning attention; give your best focus to what you want to build, not what shouts loudest.",
      "A rough draft on paper is infinitely closer to finished than a flawless idea stuck in your head.",
      "Progress rarely announces itself in the moment—look back three months and notice the distance covered.",
      "When motivation dips, lean on simple routines that carry you smoothly through the middle.",
      "Every skill that looks effortless today began with someone willing to be awkward at day one.",
      "Swap 'I have to finish everything' for 'I only need to make clean headway on one thing.'",
      "Consistent small deposits compound quietly until one morning the results look sudden.",
      "Rest intentionally so when it is time to push, you have real strength behind your effort.",
      "Do not let a slow morning rewrite the story of your entire day—noon is always a fresh start.",
      "Pick one meaningful priority, close the spare tabs, and give it your undivided care.",
      "Curiosity turns daunting problems into puzzles worth exploring.",
      "Notice what drains your spark and politely schedule less of it where you can.",
      "Courage is rarely dramatic; most days it looks like sending the message or turning the page.",
      "Write down what you learned from today's friction so you never pay for the same lesson twice.",
      "You are allowed to outgrow old habits that once kept you comfortable.",
      "Ambition without steadiness burns out; steadiness with purpose finishes the journey.",
      "Stop waiting for the mood to strike—let the first five minutes create the mood.",
      "Direction matters far more than speed; steady bearings always reach the harbour.",
      "Turn vague worries into concrete next steps on paper where you can actually see their size.",
      "Celebrate the days you kept going quietly without applause.",
      "A setback is just data showing where to adjust your footing next.",
      "Leave the workspace clearer tonight than you found it so tomorrow begins with ease.",
      "Choose effort you can sustain for months rather than sprints that leave you empty.",
      "Great outcomes grow from caring about details when nobody else is watching.",
      "Ask 'What would make today feel honest and worthwhile?' and let that answer guide the next hour.",
      "Confidence deepens every time you keep moving through a little uncertainty.",
      "Replace all-or-nothing thinking with 'What is one constructive thing I can complete right now?'",
      "Your attention is scarce currency—invest it in things that leave you stronger afterward.",
      "Nobody builds anything lasting in a single afternoon; honour the craft of steady bricklaying.",
      "Keep a record of your wins, however modest, for days when perspective grows foggy.",
      "Action quiets overthinking faster than a hundred mental rehearsals ever could.",
      "Be stubborn about your principles and flexible about your methods.",
      "What feels challenging this week is quietly training your capacity for next month.",
      "End today knowing you gave honest care to what mattered most.",
    )

  /** Preserved alias for existing callers expecting `prompts`. */
  val prompts: List<String>
    get() = affirmations

  fun listForCategory(category: InspirationCategory): List<String> =
    when (category) {
      InspirationCategory.AFFIRMATIONS -> affirmations
      InspirationCategory.MOTIVATIONAL_NOTES -> motivationalNotes
    }

  fun randomPrompt(
    category: InspirationCategory = InspirationCategory.AFFIRMATIONS,
    excluding: String? = null,
    random: Random = Random.Default,
  ): String {
    val source = listForCategory(category)
    val candidates = if (excluding != null && source.size > 1) source.filter { it != excluding } else source
    val pool = candidates.ifEmpty { source }
    return pool[random.nextInt(pool.size)]
  }

  fun randomPrompt(excluding: String? = null, random: Random = Random.Default): String =
    randomPrompt(category = InspirationCategory.AFFIRMATIONS, excluding = excluding, random = random)
}
