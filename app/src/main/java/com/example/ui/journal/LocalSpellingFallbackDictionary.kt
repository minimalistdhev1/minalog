package com.example.ui.journal

import java.util.Locale

/**
 * High-precision offline fallback spelling checker used ONLY when the system
 * TextServicesManager / SpellCheckerSession is unavailable on the device.
 *
 * By design, this fallback never flags unfamiliar correctly spelled words or proper nouns; it
 * only flags unambiguous misspellings and uncontroversial missing-apostrophe contractions in the
 * active writing language.
 */
object LocalSpellingFallbackDictionary {

  private val englishTypos: Map<String, List<String>> =
    mapOf(
      "teh" to listOf("the"),
      "adn" to listOf("and"),
      "taht" to listOf("that"),
      "waht" to listOf("what"),
      "wiht" to listOf("with"),
      "whit" to listOf("with"),
      "wich" to listOf("which"),
      "whitch" to listOf("which"),
      "yuor" to listOf("your"),
      "abuot" to listOf("about"),
      "jsut" to listOf("just"),
      "becuase" to listOf("because"),
      "becasue" to listOf("because"),
      "beacuse" to listOf("because"),
      "todya" to listOf("today"),
      "yestarday" to listOf("yesterday"),
      "tommorow" to listOf("tomorrow"),
      "tommorrow" to listOf("tomorrow"),
      "recieve" to listOf("receive"),
      "recieved" to listOf("received"),
      "percieve" to listOf("perceive"),
      "beleive" to listOf("believe"),
      "beleived" to listOf("believed"),
      "freind" to listOf("friend"),
      "freinds" to listOf("friends"),
      "wierd" to listOf("weird"),
      "thier" to listOf("their"),
      "seperate" to listOf("separate"),
      "seperated" to listOf("separated"),
      "seperately" to listOf("separately"),
      "definately" to listOf("definitely"),
      "definitly" to listOf("definitely"),
      "occured" to listOf("occurred"),
      "occurence" to listOf("occurrence"),
      "occurance" to listOf("occurrence"),
      "accomodate" to listOf("accommodate"),
      "writting" to listOf("writing"),
      "grammer" to listOf("grammar"),
      "speeling" to listOf("spelling"),
      "speling" to listOf("spelling"),
      "mispell" to listOf("misspell"),
      "mispelled" to listOf("misspelled"),
      "mispeled" to listOf("misspelled"),
      "journel" to listOf("journal"),
      "untill" to listOf("until"),
      "calender" to listOf("calendar"),
      "enviroment" to listOf("environment"),
      "existance" to listOf("existence"),
      "goverment" to listOf("government"),
      "immediatly" to listOf("immediately"),
      "independant" to listOf("independent"),
      "knowlege" to listOf("knowledge"),
      "neccessary" to listOf("necessary"),
      "necesary" to listOf("necessary"),
      "priviledge" to listOf("privilege"),
      "privelege" to listOf("privilege"),
      "recomend" to listOf("recommend"),
      "reccomend" to listOf("recommend"),
      "refered" to listOf("referred"),
      "rythm" to listOf("rhythm"),
      "succesful" to listOf("successful"),
      "sucess" to listOf("success"),
      "truely" to listOf("truly"),
      "happines" to listOf("happiness"),
      "gratfull" to listOf("grateful"),
      "gratefull" to listOf("grateful"),
      "beautifull" to listOf("beautiful"),
      "beuatiful" to listOf("beautiful"),
      "wonderfull" to listOf("wonderful"),
      "wondeful" to listOf("wonderful"),
      "thoughtfull" to listOf("thoughtful"),
      "usefull" to listOf("useful"),
      "begining" to listOf("beginning"),
      "bussiness" to listOf("business"),
      "cemetary" to listOf("cemetery"),
      "changable" to listOf("changeable"),
      "collegue" to listOf("colleague"),
      "commited" to listOf("committed"),
      "concious" to listOf("conscious"),
      "curiousity" to listOf("curiosity"),
      "dissapoint" to listOf("disappoint"),
      "dissapointed" to listOf("disappointed"),
      "embarass" to listOf("embarrass"),
      "embarassed" to listOf("embarrassed"),
      "exagerate" to listOf("exaggerate"),
      "familar" to listOf("familiar"),
      "finaly" to listOf("finally"),
      "flourescent" to listOf("fluorescent"),
      "foriegn" to listOf("foreign"),
      "fourty" to listOf("forty"),
      "foward" to listOf("forward"),
      "fullfil" to listOf("fulfill"),
      "guage" to listOf("gauge"),
      "happend" to listOf("happened"),
      "harrass" to listOf("harass"),
      "humourous" to listOf("humorous"),
      "hygene" to listOf("hygiene"),
      "ignorence" to listOf("ignorance"),
      "immitate" to listOf("imitate"),
      "incidently" to listOf("incidentally"),
      "inteligence" to listOf("intelligence"),
      "intresting" to listOf("interesting"),
      "irresistable" to listOf("irresistible"),
      "liason" to listOf("liaison"),
      "libary" to listOf("library"),
      "littel" to listOf("little"),
      "maintainance" to listOf("maintenance"),
      "medeval" to listOf("medieval"),
      "millenium" to listOf("millennium"),
      "minature" to listOf("miniature"),
      "mischievious" to listOf("mischievous"),
      "nieghbor" to listOf("neighbor", "neighbour"),
      "noticable" to listOf("noticeable"),
      "occasionaly" to listOf("occasionally"),
      "omision" to listOf("omission"),
      "origional" to listOf("original"),
      "outragous" to listOf("outrageous"),
      "parralel" to listOf("parallel"),
      "passtime" to listOf("pastime"),
      "perseverence" to listOf("perseverance"),
      "personel" to listOf("personnel", "personal"),
      "posess" to listOf("possess"),
      "posible" to listOf("possible"),
      "preceed" to listOf("precede"),
      "prefered" to listOf("preferred"),
      "presance" to listOf("presence"),
      "probaly" to listOf("probably"),
      "probly" to listOf("probably"),
      "profesor" to listOf("professor"),
      "promiss" to listOf("promise"),
      "pronounciation" to listOf("pronunciation"),
      "publically" to listOf("publicly"),
      "questionaire" to listOf("questionnaire"),
      "realy" to listOf("really"),
      "recepient" to listOf("recipient"),
      "rediculous" to listOf("ridiculous"),
      "religous" to listOf("religious"),
      "rember" to listOf("remember"),
      "repitition" to listOf("repetition"),
      "resistence" to listOf("resistance"),
      "responsability" to listOf("responsibility"),
      "restaurent" to listOf("restaurant"),
      "scedule" to listOf("schedule"),
      "schedual" to listOf("schedule"),
      "sentance" to listOf("sentence"),
      "shineing" to listOf("shining"),
      "sieze" to listOf("seize"),
      "similer" to listOf("similar"),
      "sincerly" to listOf("sincerely"),
      "speach" to listOf("speech"),
      "strenght" to listOf("strength"),
      "studing" to listOf("studying"),
      "supose" to listOf("suppose"),
      "suprise" to listOf("surprise"),
      "temperture" to listOf("temperature"),
      "tendancy" to listOf("tendency"),
      "therefor" to listOf("therefore"),
      "threshhold" to listOf("threshold"),
      "tounge" to listOf("tongue"),
      "unfortunatly" to listOf("unfortunately"),
      "vaccum" to listOf("vacuum"),
      "vegtable" to listOf("vegetable"),
      "wheather" to listOf("whether", "weather"),
      "withold" to listOf("withhold"),
      "yeild" to listOf("yield"),
      "correctt" to listOf("correct"),
      "thiss" to listOf("this"),
      "helo" to listOf("hello"),
      "wrold" to listOf("world"),
      "messge" to listOf("message"),
      "anothr" to listOf("another"),
      "somethign" to listOf("something"),
      "everthing" to listOf("everything"),
      "everythng" to listOf("everything"),
      "nothign" to listOf("nothing"),
      "anythign" to listOf("anything"),
      "pepole" to listOf("people"),
      "peopel" to listOf("people"),
      "beter" to listOf("better"),
      "diffrent" to listOf("different"),
      "improtant" to listOf("important"),
      "importnat" to listOf("important"),
      "thansk" to listOf("thanks"),
      "thnaks" to listOf("thanks"),
      "pleae" to listOf("please"),
      "plase" to listOf("please"),
      "sory" to listOf("sorry"),
      "sorrry" to listOf("sorry"),
      "alwyas" to listOf("always"),
      "usally" to listOf("usually"),
      "usualy" to listOf("usually"),
      "generaly" to listOf("generally"),
      "dont" to listOf("don't"),
      "didnt" to listOf("didn't"),
      "doesnt" to listOf("doesn't"),
      "isnt" to listOf("isn't"),
      "wasnt" to listOf("wasn't"),
      "werent" to listOf("weren't"),
      "hasnt" to listOf("hasn't"),
      "havent" to listOf("haven't"),
      "hadnt" to listOf("hadn't"),
      "wouldnt" to listOf("wouldn't"),
      "couldnt" to listOf("couldn't"),
      "shouldnt" to listOf("shouldn't"),
      "ive" to listOf("I've"),
      "youre" to listOf("you're"),
      "theyre" to listOf("they're"),
      "youve" to listOf("you've"),
      "weve" to listOf("we've"),
      "theyve" to listOf("they've"),
      "thats" to listOf("that's"),
      "whats" to listOf("what's"),
      "wheres" to listOf("where's"),
      "theres" to listOf("there's"),
      "tomorow" to listOf("tomorrow"),
      "misstake" to listOf("mistake"),
      "helllo" to listOf("hello"),
      "langauge" to listOf("language"),
      "sentense" to listOf("sentence"),
      "paragraf" to listOf("paragraph"),
      "writng" to listOf("writing"),
      "corect" to listOf("correct"),
      "happyness" to listOf("happiness"),
      "thankfull" to listOf("thankful"),
      "experiance" to listOf("experience"),
      "experince" to listOf("experience"),
      "importnt" to listOf("important"),
      "diferent" to listOf("different"),
      "comming" to listOf("coming"),
      "acheive" to listOf("achieve"),
      "adress" to listOf("address"),
      "basicly" to listOf("basically"),
      "actualy" to listOf("actually"),
      "completly" to listOf("completely"),
      "absolutly" to listOf("absolutely"),
      "defintely" to listOf("definitely"),
      "remembr" to listOf("remember"),
      "mornng" to listOf("morning"),
      "evning" to listOf("evening"),
      "todday" to listOf("today"),
      "yesterdy" to listOf("yesterday"),
      "jounral" to listOf("journal"),
      "jurnal" to listOf("journal"),
    )

  private val spanishTypos: Map<String, List<String>> =
    mapOf(
      "nesecito" to listOf("necesito"),
      "desicion" to listOf("decisión"),
      "grasias" to listOf("gracias"),
      "qiero" to listOf("quiero"),
      "tamben" to listOf("también"),
      "porqe" to listOf("porque", "por qué"),
      "tengo" to emptyList(), // handled defensively below; valid word never included in typos
      "vien" to listOf("bien"),
      "acer" to listOf("hacer"),
      "haver" to listOf("haber", "a ver"),
      "exelente" to listOf("excelente"),
      "escribirr" to listOf("escribir"),
    ).filterValues { it.isNotEmpty() }

  private val frenchTypos: Map<String, List<String>> =
    mapOf(
      "toujour" to listOf("toujours"),
      "beaucoups" to listOf("beaucoup"),
      "parceque" to listOf("parce que"),
      "bientot" to listOf("bientôt"),
      "aujoudhui" to listOf("aujourd'hui"),
      "maintenent" to listOf("maintenant"),
      "merçi" to listOf("merci"),
      "ecrire" to listOf("écrire"),
    )

  private val germanTypos: Map<String, List<String>> =
    mapOf(
      "vieleicht" to listOf("vielleicht"),
      "standart" to listOf("Standard"),
      "naturlich" to listOf("natürlich"),
      "wiedersehn" to listOf("Wiedersehen"),
      "scheiben" to emptyList(),
      "schriebn" to listOf("schreiben"),
      "wirklichh" to listOf("wirklich"),
    ).filterValues { it.isNotEmpty() }

  private val wordRegex = Regex("\\b[\\p{L}']+\\b")

  fun checkParagraph(
    paragraph: String,
    locale: Locale,
    ignoredWords: Set<String> = emptySet(),
  ): List<WritingIssueSpan> {
    if (paragraph.isBlank()) return emptyList()
    val lang = locale.language.lowercase(Locale.ROOT)
    val table =
      when (lang) {
        "en" -> englishTypos
        "es" -> spanishTypos
        "fr" -> frenchTypos
        "de" -> germanTypos
        else -> return emptyList()
      }

    val results = mutableListOf<WritingIssueSpan>()
    for (match in wordRegex.findAll(paragraph)) {
      val token = match.value
      if (token.length <= 1) continue
      if (isUrlOrEmailContext(paragraph, match.range.first, match.range.last + 1)) continue
      val lower = token.lowercase(Locale.ROOT)
      if (ignoredWords.contains(lower)) continue
      val suggestions = table[lower] ?: continue
      results.add(
        WritingIssueSpan(
          start = match.range.first,
          end = match.range.last + 1,
          type = WritingIssueType.SPELLING,
          originalText = token,
          suggestions = suggestions.map { matchCase(token, it) }.distinct(),
          reason = "Possible spelling mistake",
        )
      )
    }
    return results
  }

  fun suggestionsFor(token: String, locale: Locale): List<String> {
    if (token.isBlank()) return emptyList()
    val table =
      when (locale.language.lowercase(Locale.ROOT)) {
        "en" -> englishTypos
        "es" -> spanishTypos
        "fr" -> frenchTypos
        "de" -> germanTypos
        else -> return emptyList()
      }
    val raw = table[token.lowercase(Locale.ROOT)] ?: return emptyList()
    return raw.map { matchCase(token, it) }.distinct()
  }

  private fun isUrlOrEmailContext(text: String, start: Int, end: Int): Boolean {
    val left = (start - 1).coerceAtLeast(0)
    val right = end.coerceAtMost(text.length)
    val beforeChar = if (start > 0) text[left] else ' '
    val afterChar = if (right < text.length) text[right] else ' '
    if (beforeChar == '@' || afterChar == '@' || beforeChar == '/' || afterChar == '/') return true
    if (beforeChar == '.' || afterChar == '.') {
      val lineSlice = text.substring((start - 16).coerceAtLeast(0), (end + 16).coerceAtMost(text.length))
      if (lineSlice.contains("://") || lineSlice.contains("www.") || lineSlice.contains("@")) {
        return true
      }
    }
    return false
  }

  private fun matchCase(original: String, suggestion: String): String {
    if (suggestion.startsWith("I'")) return suggestion
    if (original.isNotEmpty() && original.all { !it.isLetter() || it.isUpperCase() }) {
      return suggestion.uppercase(Locale.ROOT)
    }
    if (original.firstOrNull()?.isUpperCase() == true && suggestion.firstOrNull()?.isLowerCase() == true) {
      return suggestion.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
    return suggestion
  }
}
