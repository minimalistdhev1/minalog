package com.example.data.local

/**
 * Curated thematic categories for the built-in Inspire Me affirmation collection.
 * Ordered 1..20 with 10 initial affirmations per category (extensible over time).
 */
enum class AffirmationThemeCategory(
  val number: Int,
  val id: String,
  val title: String,
) {
  SELF_WORTH(1, "self_worth", "Self-worth & self-acceptance"),
  CONFIDENCE(2, "confidence", "Confidence & self-belief"),
  COURAGE(3, "courage", "Courage & overcoming fear"),
  INNER_CALM(4, "inner_calm", "Inner calm & stillness"),
  PATIENCE(5, "patience", "Patience & gentle progress"),
  RESILIENCE(6, "resilience", "Resilience & recovery"),
  BOUNDARIES(7, "boundaries", "Boundaries & self-respect"),
  MINDFULNESS(8, "mindfulness", "Mindfulness & presence"),
  EMOTIONAL_CLARITY(9, "emotional_clarity", "Emotional clarity & honesty"),
  GRATITUDE(10, "gratitude", "Gratitude & simple joy"),
  SELF_COMPASSION(11, "self_compassion", "Self-compassion & forgiveness"),
  CONSISTENCY(12, "consistency", "Consistency & quiet discipline"),
  ADAPTABILITY(13, "adaptability", "Adaptability & change"),
  PURPOSE(14, "purpose", "Purpose & direction"),
  CURIOSITY(15, "curiosity", "Curiosity & lifelong learning"),
  REST(16, "rest", "Rest & sustainable energy"),
  HOPE(17, "hope", "Hope & steady optimism"),
  AUTHENTICITY(18, "authenticity", "Voice & authenticity"),
  GROUNDED_ACTION(19, "grounded_action", "Focus & grounded action"),
  QUIET_STRENGTH(20, "quiet_strength", "Quiet strength & hidden gems");

  val numberedTitle: String
    get() = "${number.toString().padStart(2, '0')}. $title"
}

/**
 * A single built-in Inspire Me affirmation entry with a stable ID and theme category.
 * User-created affirmations remain stored separately in Room and are never modified by this catalog.
 */
data class BuiltInAffirmation(
  val id: String,
  val category: AffirmationThemeCategory,
  val text: String,
  val enabled: Boolean = true,
) {
  val categoryId: String
    get() = category.id

  val categoryTitle: String
    get() = category.title
}

object BuiltInAffirmationsCatalog {

  val entries: List<BuiltInAffirmation> =
    listOf(
      // 01. Self-worth & self-acceptance (1-10)
      entry(1, AffirmationThemeCategory.SELF_WORTH, "I am enough, even on the days I doubt it."),
      entry(2, AffirmationThemeCategory.SELF_WORTH, "My worth does not shrink when someone fails to see it."),
      entry(3, AffirmationThemeCategory.SELF_WORTH, "I deserve the kindness I so freely give."),
      entry(4, AffirmationThemeCategory.SELF_WORTH, "I do not have to earn the right to exist peacefully."),
      entry(5, AffirmationThemeCategory.SELF_WORTH, "I am allowed to be a work in progress."),
      entry(6, AffirmationThemeCategory.SELF_WORTH, "I can accept myself without having everything figured out."),
      entry(7, AffirmationThemeCategory.SELF_WORTH, "I am more than my mistakes and unfinished plans."),
      entry(8, AffirmationThemeCategory.SELF_WORTH, "I deserve to take up space without apologising."),
      entry(9, AffirmationThemeCategory.SELF_WORTH, "I am learning to become my own safe place."),
      entry(10, AffirmationThemeCategory.SELF_WORTH, "I do not need to become someone else to be valuable."),

      // 02. Confidence & self-belief (11-20)
      entry(11, AffirmationThemeCategory.CONFIDENCE, "I trust myself to figure things out."),
      entry(12, AffirmationThemeCategory.CONFIDENCE, "I have more strength than my doubts suggest."),
      entry(13, AffirmationThemeCategory.CONFIDENCE, "My voice deserves to be heard."),
      entry(14, AffirmationThemeCategory.CONFIDENCE, "I can walk into unfamiliar places with confidence."),
      entry(15, AffirmationThemeCategory.CONFIDENCE, "I do not need everyone's approval to believe in myself."),
      entry(16, AffirmationThemeCategory.CONFIDENCE, "I am capable of learning what I do not yet know."),
      entry(17, AffirmationThemeCategory.CONFIDENCE, "I can be nervous and still be courageous."),
      entry(18, AffirmationThemeCategory.CONFIDENCE, "I will not make myself smaller to make others comfortable."),
      entry(19, AffirmationThemeCategory.CONFIDENCE, "I am becoming someone I can confidently rely on."),
      entry(20, AffirmationThemeCategory.CONFIDENCE, "I give myself permission to try."),

      // 03. Courage & overcoming fear (21-30)
      entry(21, AffirmationThemeCategory.COURAGE, "Fear can walk beside me without deciding my direction."),
      entry(22, AffirmationThemeCategory.COURAGE, "I can take the first step before I feel completely ready."),
      entry(23, AffirmationThemeCategory.COURAGE, "I will not let one difficult moment define who I am."),
      entry(24, AffirmationThemeCategory.COURAGE, "Discomfort often means I am growing past old limits."),
      entry(25, AffirmationThemeCategory.COURAGE, "Small acts of bravery still count as courage."),
      entry(26, AffirmationThemeCategory.COURAGE, "I can face uncertainty one calm decision at a time."),
      entry(27, AffirmationThemeCategory.COURAGE, "My past doubts do not hold authority over my next chapter."),
      entry(28, AffirmationThemeCategory.COURAGE, "I choose steady forward movement over waiting for perfection."),
      entry(29, AffirmationThemeCategory.COURAGE, "I can ask hard questions and stay open to honest answers."),
      entry(30, AffirmationThemeCategory.COURAGE, "Every fear I meet squarely loses some of its weight."),

      // 04. Inner calm & stillness (31-40)
      entry(31, AffirmationThemeCategory.INNER_CALM, "I move through today at a calm, deliberate pace."),
      entry(32, AffirmationThemeCategory.INNER_CALM, "Peace begins with the next slow breath I take."),
      entry(33, AffirmationThemeCategory.INNER_CALM, "I do not have to carry every urgency at once."),
      entry(34, AffirmationThemeCategory.INNER_CALM, "My mind is allowed to settle and quiet the noise."),
      entry(35, AffirmationThemeCategory.INNER_CALM, "I can meet busy hours without surrendering my inner peace."),
      entry(36, AffirmationThemeCategory.INNER_CALM, "Stillness helps me hear what truly matters."),
      entry(37, AffirmationThemeCategory.INNER_CALM, "I release tension I no longer need to hold."),
      entry(38, AffirmationThemeCategory.INNER_CALM, "Calmness is a strength I can return to at any hour."),
      entry(39, AffirmationThemeCategory.INNER_CALM, "I give myself space to pause before responding."),
      entry(40, AffirmationThemeCategory.INNER_CALM, "Even when the day is loud, I can keep a quiet centre."),

      // 05. Patience & gentle progress (41-50)
      entry(41, AffirmationThemeCategory.PATIENCE, "Every small step forward is meaningful progress."),
      entry(42, AffirmationThemeCategory.PATIENCE, "I welcome growth at the speed of genuine understanding."),
      entry(43, AffirmationThemeCategory.PATIENCE, "Slow progress is still movement in the right direction."),
      entry(44, AffirmationThemeCategory.PATIENCE, "My pace is allowed to match the season of life I am in."),
      entry(45, AffirmationThemeCategory.PATIENCE, "I deserve patience while I learn unfamiliar skills."),
      entry(46, AffirmationThemeCategory.PATIENCE, "Lasting roots grow quietly beneath the surface before they show."),
      entry(47, AffirmationThemeCategory.PATIENCE, "I do not need to rush what takes time to mature."),
      entry(48, AffirmationThemeCategory.PATIENCE, "Celebrating modest gains keeps my momentum honest and steady."),
      entry(49, AffirmationThemeCategory.PATIENCE, "I am allowed to take the time required to do things well."),
      entry(50, AffirmationThemeCategory.PATIENCE, "Today's small effort contributes to tomorrow's confidence."),

      // 06. Resilience & recovery (51-60)
      entry(51, AffirmationThemeCategory.RESILIENCE, "I have already survived days I once thought I could not."),
      entry(52, AffirmationThemeCategory.RESILIENCE, "A setback is a detour, not the end of my path."),
      entry(53, AffirmationThemeCategory.RESILIENCE, "I am resilient, adaptable, and wiser than I was a year ago."),
      entry(54, AffirmationThemeCategory.RESILIENCE, "I can begin again cleanly at any point in the day."),
      entry(55, AffirmationThemeCategory.RESILIENCE, "Healing and rebuilding do not happen in a straight line."),
      entry(56, AffirmationThemeCategory.RESILIENCE, "I bend under pressure without losing who I am."),
      entry(57, AffirmationThemeCategory.RESILIENCE, "Every obstacle I outlast deepens my quiet endurance."),
      entry(58, AffirmationThemeCategory.RESILIENCE, "I allow myself to recover rather than forcing immediate perfection."),
      entry(59, AffirmationThemeCategory.RESILIENCE, "Hard chapters teach me what truly sustains me."),
      entry(60, AffirmationThemeCategory.RESILIENCE, "I trust my capacity to rebuild steadiness after disruption."),

      // 07. Boundaries & self-respect (61-70)
      entry(61, AffirmationThemeCategory.BOUNDARIES, "I honour my boundaries and protect my quiet energy."),
      entry(62, AffirmationThemeCategory.BOUNDARIES, "Saying no with kindness is an act of self-respect."),
      entry(63, AffirmationThemeCategory.BOUNDARIES, "I am not responsible for fixing everyone else's discomfort."),
      entry(64, AffirmationThemeCategory.BOUNDARIES, "My time and attention deserve thoughtful stewardship."),
      entry(65, AffirmationThemeCategory.BOUNDARIES, "Healthy limits allow me to show up with genuine care."),
      entry(66, AffirmationThemeCategory.BOUNDARIES, "I can step away from conversations that drain my clarity."),
      entry(67, AffirmationThemeCategory.BOUNDARIES, "I listen when my body and mind signal that enough is enough."),
      entry(68, AffirmationThemeCategory.BOUNDARIES, "Protecting my peace does not require an apology."),
      entry(69, AffirmationThemeCategory.BOUNDARIES, "I choose commitments that align with my real capacity."),
      entry(70, AffirmationThemeCategory.BOUNDARIES, "Respecting myself sets the standard for how I allow myself to be treated."),

      // 08. Mindfulness & presence (71-80)
      entry(71, AffirmationThemeCategory.MINDFULNESS, "My focus belongs to the present moment right in front of me."),
      entry(72, AffirmationThemeCategory.MINDFULNESS, "Today I choose presence over unnecessary pressure."),
      entry(73, AffirmationThemeCategory.MINDFULNESS, "I notice the details of this ordinary hour with fresh eyes."),
      entry(74, AffirmationThemeCategory.MINDFULNESS, "I release yesterday's weight and greet this moment clearly."),
      entry(75, AffirmationThemeCategory.MINDFULNESS, "I do not need to live next week before today has finished."),
      entry(76, AffirmationThemeCategory.MINDFULNESS, "One unhurried breath can bring me back to where my feet stand."),
      entry(77, AffirmationThemeCategory.MINDFULNESS, "Clarity arrives when I slow down long enough to pay attention."),
      entry(78, AffirmationThemeCategory.MINDFULNESS, "I can experience a passing emotion without becoming swept away by it."),
      entry(79, AffirmationThemeCategory.MINDFULNESS, "Listening deeply brings richness to simple moments."),
      entry(80, AffirmationThemeCategory.MINDFULNESS, "Right here, right now, I have room to breathe."),

      // 09. Emotional clarity & honesty (81-90)
      entry(81, AffirmationThemeCategory.EMOTIONAL_CLARITY, "My thoughts and feelings deserve space and honest reflection."),
      entry(82, AffirmationThemeCategory.EMOTIONAL_CLARITY, "I can name what I feel without judging myself for feeling it."),
      entry(83, AffirmationThemeCategory.EMOTIONAL_CLARITY, "Honesty with myself opens the door to real relief."),
      entry(84, AffirmationThemeCategory.EMOTIONAL_CLARITY, "Emotions are messengers, not commands I have to obey blindly."),
      entry(85, AffirmationThemeCategory.EMOTIONAL_CLARITY, "I allow myself to grieve what ended while making room for what grows."),
      entry(86, AffirmationThemeCategory.EMOTIONAL_CLARITY, "I can hold mixed feelings gently without forcing simple labels."),
      entry(87, AffirmationThemeCategory.EMOTIONAL_CLARITY, "Writing honestly helps untangle what feels knotted inside."),
      entry(88, AffirmationThemeCategory.EMOTIONAL_CLARITY, "I trust my own judgement and listen carefully to my intuition."),
      entry(89, AffirmationThemeCategory.EMOTIONAL_CLARITY, "Noticing what drains me is just as useful as noticing what uplifts me."),
      entry(90, AffirmationThemeCategory.EMOTIONAL_CLARITY, "I give myself permission to feel human today."),

      // 10. Gratitude & simple joy (91-100)
      entry(91, AffirmationThemeCategory.GRATITUDE, "Even an ordinary day holds room for gratitude and wonder."),
      entry(92, AffirmationThemeCategory.GRATITUDE, "Today I notice small moments of warmth and stillness."),
      entry(93, AffirmationThemeCategory.GRATITUDE, "I let joy arrive in simple, unspectacular moments."),
      entry(94, AffirmationThemeCategory.GRATITUDE, "Appreciating what is steady right now grounds my perspective."),
      entry(95, AffirmationThemeCategory.GRATITUDE, "Small comforts deserve to be savoured rather than rushed past."),
      entry(96, AffirmationThemeCategory.GRATITUDE, "I am thankful for the quiet people and habits that support me."),
      entry(97, AffirmationThemeCategory.GRATITUDE, "Noticeable beauty exists in routine mornings when I look closely."),
      entry(98, AffirmationThemeCategory.GRATITUDE, "Gratitude softens stress without ignoring reality."),
      entry(99, AffirmationThemeCategory.GRATITUDE, "I celebrate how far I have travelled, not only what lies ahead."),
      entry(100, AffirmationThemeCategory.GRATITUDE, "There is quiet abundance in having enough for today."),

      // 11. Self-compassion & forgiveness (101-110)
      entry(101, AffirmationThemeCategory.SELF_COMPASSION, "I speak to myself today with the kindness I offer a close friend."),
      entry(102, AffirmationThemeCategory.SELF_COMPASSION, "I meet mistakes with honesty instead of shame."),
      entry(103, AffirmationThemeCategory.SELF_COMPASSION, "I forgive my younger self for not knowing what I know now."),
      entry(104, AffirmationThemeCategory.SELF_COMPASSION, "Harshness does not help me grow; steady care does."),
      entry(105, AffirmationThemeCategory.SELF_COMPASSION, "I am allowed to be gentle with myself when my energy is low."),
      entry(106, AffirmationThemeCategory.SELF_COMPASSION, "One imperfect afternoon does not undo weeks of sincere effort."),
      entry(107, AffirmationThemeCategory.SELF_COMPASSION, "I release old self-criticism that no longer teaches me anything useful."),
      entry(108, AffirmationThemeCategory.SELF_COMPASSION, "I can hold myself accountable without being cruel to myself."),
      entry(109, AffirmationThemeCategory.SELF_COMPASSION, "Compassion toward myself makes it easier to extend grace to others."),
      entry(110, AffirmationThemeCategory.SELF_COMPASSION, "I offer myself warmth on the days I feel furthest from my best."),

      // 12. Consistency & quiet discipline (111-120)
      entry(111, AffirmationThemeCategory.CONSISTENCY, "Quiet consistency carries me further than rushed perfection."),
      entry(112, AffirmationThemeCategory.CONSISTENCY, "Keeping small promises to myself builds deep self-trust."),
      entry(113, AffirmationThemeCategory.CONSISTENCY, "Showing up for ten honest minutes counts more than waiting for an ideal day."),
      entry(114, AffirmationThemeCategory.CONSISTENCY, "Steady daily habits shape my future gently over time."),
      entry(115, AffirmationThemeCategory.CONSISTENCY, "I honour the craft of patient, unhurried bricklaying."),
      entry(116, AffirmationThemeCategory.CONSISTENCY, "Discipline works best when it feels like self-care rather than punishment."),
      entry(117, AffirmationThemeCategory.CONSISTENCY, "Returning after a missed day matters more than never stumbling."),
      entry(118, AffirmationThemeCategory.CONSISTENCY, "My future self benefits from the quiet care I practise today."),
      entry(119, AffirmationThemeCategory.CONSISTENCY, "Small, repeatable rhythms keep me grounded when motivation fluctuates."),
      entry(120, AffirmationThemeCategory.CONSISTENCY, "Steady attention turns ordinary routines into dependable strength."),

      // 13. Adaptability & change (121-130)
      entry(121, AffirmationThemeCategory.ADAPTABILITY, "I choose gentleness over rigidity when plans unexpectedly shift."),
      entry(122, AffirmationThemeCategory.ADAPTABILITY, "I am allowed to outgrow habits and expectations that no longer fit."),
      entry(123, AffirmationThemeCategory.ADAPTABILITY, "Changing my mind with new wisdom is a sign of growth."),
      entry(124, AffirmationThemeCategory.ADAPTABILITY, "I can adjust my sails without abandoning my destination."),
      entry(125, AffirmationThemeCategory.ADAPTABILITY, "New seasons invite fresh routines rather than old perfectionism."),
      entry(126, AffirmationThemeCategory.ADAPTABILITY, "I remain grounded inside myself even while circumstances evolve."),
      entry(127, AffirmationThemeCategory.ADAPTABILITY, "Transition feels uncomfortable before it feels natural, and that is okay."),
      entry(128, AffirmationThemeCategory.ADAPTABILITY, "I let go of timelines that no longer serve who I am becoming."),
      entry(129, AffirmationThemeCategory.ADAPTABILITY, "Flexibility allows me to meet surprises with resourcefulness."),
      entry(130, AffirmationThemeCategory.ADAPTABILITY, "Every ending clears space for something truer to take root."),

      // 14. Purpose & direction (131-140)
      entry(131, AffirmationThemeCategory.PURPOSE, "Direction matters far more than speed."),
      entry(132, AffirmationThemeCategory.PURPOSE, "I invest my energy in what genuinely aligns with my values."),
      entry(133, AffirmationThemeCategory.PURPOSE, "I do not need the whole staircase visible to honour the next step."),
      entry(134, AffirmationThemeCategory.PURPOSE, "Meaning comes from how sincerely I live today, not only big milestones."),
      entry(135, AffirmationThemeCategory.PURPOSE, "I choose paths that respect both my craft and my wellbeing."),
      entry(136, AffirmationThemeCategory.PURPOSE, "My definition of success is allowed to look quiet and personal."),
      entry(137, AffirmationThemeCategory.PURPOSE, "Comparing my chapter to someone else's timeline steals clarity from my own."),
      entry(138, AffirmationThemeCategory.PURPOSE, "I pause often enough to check that what I chase still matters to me."),
      entry(139, AffirmationThemeCategory.PURPOSE, "Living intentionally begins with one honest choice at a time."),
      entry(140, AffirmationThemeCategory.PURPOSE, "I trust the quiet thread connecting my small, faithful efforts."),

      // 15. Curiosity & lifelong learning (141-150)
      entry(141, AffirmationThemeCategory.CURIOSITY, "My curiosity is stronger than my hesitation."),
      entry(142, AffirmationThemeCategory.CURIOSITY, "I do not have to be an expert on day one to belong in the room."),
      entry(143, AffirmationThemeCategory.CURIOSITY, "Every question I ask brings me closer to clear understanding."),
      entry(144, AffirmationThemeCategory.CURIOSITY, "Mistakes are raw material for sharper learning."),
      entry(145, AffirmationThemeCategory.CURIOSITY, "I stay open to insights from unexpected places today."),
      entry(146, AffirmationThemeCategory.CURIOSITY, "Wondering 'what can this teach me?' turns friction into fuel."),
      entry(147, AffirmationThemeCategory.CURIOSITY, "There is quiet joy in being a beginner again."),
      entry(148, AffirmationThemeCategory.CURIOSITY, "I trade self-judgement for genuine curiosity about how I work best."),
      entry(149, AffirmationThemeCategory.CURIOSITY, "Listening well teaches me things rushing never could."),
      entry(150, AffirmationThemeCategory.CURIOSITY, "I am always capable of learning a healthier way forward."),

      // 16. Rest & sustainable energy (151-160)
      entry(151, AffirmationThemeCategory.REST, "Rest is part of my rhythm, not a reward I have to earn through exhaustion."),
      entry(152, AffirmationThemeCategory.REST, "My worth is never measured by how empty I run myself."),
      entry(153, AffirmationThemeCategory.REST, "I allow unfinished things to wait while I care for what sustains me."),
      entry(154, AffirmationThemeCategory.REST, "Stepping back to recharge makes tomorrow's effort clearer and stronger."),
      entry(155, AffirmationThemeCategory.REST, "I honour the difference between productive focus and busy restlessness."),
      entry(156, AffirmationThemeCategory.REST, "Quiet evenings help my thoughts settle cleanly."),
      entry(157, AffirmationThemeCategory.REST, "Listening to tiredness early saves me from deeper burnout later."),
      entry(158, AffirmationThemeCategory.REST, "My body deserves patience, nourishment, and unhurried recovery."),
      entry(159, AffirmationThemeCategory.REST, "Doing less with full care often accomplishes more than frantic multitasking."),
      entry(160, AffirmationThemeCategory.REST, "Sleep and stillness restore the clarity I need for tomorrow."),

      // 17. Hope & steady optimism (161-170)
      entry(161, AffirmationThemeCategory.HOPE, "Every morning offers a clean page I get to write in my own way."),
      entry(162, AffirmationThemeCategory.HOPE, "Do not let a difficult hour rewrite the story of my entire week."),
      entry(163, AffirmationThemeCategory.HOPE, "I can hold both honest acknowledgement of today and hope for tomorrow."),
      entry(164, AffirmationThemeCategory.HOPE, "Good things are still ahead of me, even ones I cannot picture yet."),
      entry(165, AffirmationThemeCategory.HOPE, "Light returns gradually, and small brightness still counts."),
      entry(166, AffirmationThemeCategory.HOPE, "I trust the unseen work happening quietly in my favour."),
      entry(167, AffirmationThemeCategory.HOPE, "Noon is always available as a calm second start."),
      entry(168, AffirmationThemeCategory.HOPE, "Better days do not require everything around me to be solved first."),
      entry(169, AffirmationThemeCategory.HOPE, "I keep room in my mind for pleasant surprises."),
      entry(170, AffirmationThemeCategory.HOPE, "Even tiny sparks of hope deserve to be tended carefully."),

      // 18. Voice & authenticity (171-180)
      entry(171, AffirmationThemeCategory.AUTHENTICITY, "My perspective matters in the rooms I walk into."),
      entry(172, AffirmationThemeCategory.AUTHENTICITY, "I do not need to edit away my sincerity to fit in."),
      entry(173, AffirmationThemeCategory.AUTHENTICITY, "Speaking gently and clearly can coexist with strong conviction."),
      entry(174, AffirmationThemeCategory.AUTHENTICITY, "I am grounded in who I am, regardless of passing noise."),
      entry(175, AffirmationThemeCategory.AUTHENTICITY, "Being authentic invites relationships built on truth rather than performance."),
      entry(176, AffirmationThemeCategory.AUTHENTICITY, "I recognise my own values even when outside voices grow loud."),
      entry(177, AffirmationThemeCategory.AUTHENTICITY, "My life feels lighter when my actions match what I truly care about."),
      entry(178, AffirmationThemeCategory.AUTHENTICITY, "I can express a clear need without guilt or over-explaining."),
      entry(179, AffirmationThemeCategory.AUTHENTICITY, "I bring something irreducibly mine to the work I care about."),
      entry(180, AffirmationThemeCategory.AUTHENTICITY, "Staying true to myself is worth more than fleeting applause."),

      // 19. Focus & grounded action (181-190)
      entry(181, AffirmationThemeCategory.GROUNDED_ACTION, "I release what I cannot control and tend to what is in my hands."),
      entry(182, AffirmationThemeCategory.GROUNDED_ACTION, "One clear task completed thoughtfully beats ten half-started distractions."),
      entry(183, AffirmationThemeCategory.GROUNDED_ACTION, "Putting thoughts on paper helps me see the next practical move."),
      entry(184, AffirmationThemeCategory.GROUNDED_ACTION, "My presence brings steadiness to the work I touch today."),
      entry(185, AffirmationThemeCategory.GROUNDED_ACTION, "Starting imperfectly beats rehearsing endlessly in my head."),
      entry(186, AffirmationThemeCategory.GROUNDED_ACTION, "Protecting my attention lets me finish what genuinely matters."),
      entry(187, AffirmationThemeCategory.GROUNDED_ACTION, "I shrink overwhelming tasks into one calm, manageable next action."),
      entry(188, AffirmationThemeCategory.GROUNDED_ACTION, "Clear priorities create breathing room throughout my day."),
      entry(189, AffirmationThemeCategory.GROUNDED_ACTION, "Action quiets overthinking more kindly than worry ever could."),
      entry(190, AffirmationThemeCategory.GROUNDED_ACTION, "I finish today knowing I gave honest care to what mattered."),

      // 20. Quiet strength & hidden gems (191-200)
      entry(191, AffirmationThemeCategory.QUIET_STRENGTH, "There is dignity in the unseen discipline nobody else applauds."),
      entry(192, AffirmationThemeCategory.QUIET_STRENGTH, "Gentleness held under pressure is one of the rarest strengths."),
      entry(193, AffirmationThemeCategory.QUIET_STRENGTH, "Even quiet roots hold entire trees steady through storms."),
      entry(194, AffirmationThemeCategory.QUIET_STRENGTH, "What feels ordinary in me may be the exact light someone else needed today."),
      entry(195, AffirmationThemeCategory.QUIET_STRENGTH, "I carry calm into conversations even when emotions run high."),
      entry(196, AffirmationThemeCategory.QUIET_STRENGTH, "I do not need fanfare to recognise genuine growth within myself."),
      entry(197, AffirmationThemeCategory.QUIET_STRENGTH, "Steady character is built in the quiet choices made between milestones."),
      entry(198, AffirmationThemeCategory.QUIET_STRENGTH, "Some of my finest qualities work softly without asking for credit."),
      entry(199, AffirmationThemeCategory.QUIET_STRENGTH, "I am anchored by values deeper than today's passing mood."),
      entry(200, AffirmationThemeCategory.QUIET_STRENGTH, "Inside quiet moments, I carry everything required to keep going well."),
    )

  val activeEntries: List<BuiltInAffirmation>
    get() = entries.filter { it.enabled && it.id.isNotBlank() && it.text.isNotBlank() }

  private val byId: Map<String, BuiltInAffirmation> = entries.associateBy { it.id }

  fun findById(id: String?): BuiltInAffirmation? = id?.let { byId[it] }

  fun entriesForCategory(category: AffirmationThemeCategory): List<BuiltInAffirmation> =
    activeEntries.filter { it.category == category }

  private fun entry(
    index: Int,
    category: AffirmationThemeCategory,
    text: String,
  ): BuiltInAffirmation =
    BuiltInAffirmation(
      id = "inspire_${index.toString().padStart(3, '0')}",
      category = category,
      text = text,
      enabled = true,
    )
}
