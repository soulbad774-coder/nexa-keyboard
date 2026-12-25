package com.nexa.keyboard

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.util.Locale

/** Stores only local word counters, never complete messages or surrounding text. */
object LocalLearning {
    private const val PREFS = "nexa_learning"
    fun record(context: Context, word: String, editor: EditorInfo?) {
        val settings = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE)
        if (!settings.getBoolean("local_learning_enabled", false)) return
        val type = editor?.inputType ?: InputType.TYPE_CLASS_TEXT
        val klass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val noLearning = ((editor?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        val privateEditor = noLearning ||
            (klass == InputType.TYPE_CLASS_TEXT &&
                (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                 variation == InputType.TYPE_TEXT_VARIATION_URI)) ||
            (klass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (privateEditor) return
        val clean = word.lowercase(Locale.ROOT).trim().take(32)
        if (clean.length !in 2..32 || clean.any { !it.isLetter() }) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt(clean, (prefs.getInt(clean, 0) + 1).coerceAtMost(10000)).apply()
    }
    private const val BIGRAM_PREFS = "nexa_word_pairs"
    private const val TRIGRAM_PREFS = "nexa_word_triples"

    /** Learns adjacent words only when local learning is enabled and the editor is not private. */
    fun recordNextWord(context: Context, previousWord: String, word: String, editor: EditorInfo?) {
        val settings = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE)
        if (!settings.getBoolean("local_learning_enabled", false)) return
        val type = editor?.inputType ?: InputType.TYPE_CLASS_TEXT
        val klass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val noLearning = ((editor?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        val privateEditor = noLearning ||
            (klass == InputType.TYPE_CLASS_TEXT &&
                (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                 variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                 variation == InputType.TYPE_TEXT_VARIATION_URI)) ||
            (klass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (privateEditor) return
        val previous = previousWord.lowercase(Locale.ROOT).trim()
        val next = word.lowercase(Locale.ROOT).trim()
        if (previous.length !in 1..32 || next.length !in 2..32 ||
            !previous.all { it.isLetter() } ||
            !next.all { it.isLetter() }) return
        val key = "$previous|$next"
        val prefs = context.getSharedPreferences(BIGRAM_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt(key, (prefs.getInt(key, 0) + 1).coerceAtMost(10000)).apply()
    }

    /** Stores a two-word context and its following word; never stores full messages. */
    fun recordNextPair(context: Context, previousTwoWords: List<String>, word: String, editor: EditorInfo?) {
        if (previousTwoWords.size < 2) return
        val settings = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE)
        if (!settings.getBoolean("local_learning_enabled", false)) return
        val type = editor?.inputType ?: InputType.TYPE_CLASS_TEXT
        val klass = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        val noLearning = ((editor?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        val privateEditor = noLearning ||
            (klass == InputType.TYPE_CLASS_TEXT && variation in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_URI
            )) || (klass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        if (privateEditor) return
        val first = previousTwoWords[0].lowercase(Locale.ROOT).trim()
        val second = previousTwoWords[1].lowercase(Locale.ROOT).trim()
        val next = word.lowercase(Locale.ROOT).trim()
        if (listOf(first, second, next).any { it.length !in 2..32 || !it.all { ch -> ch.isLetter() } }) return
        val key = "$first|$second|$next"
        val prefs = context.getSharedPreferences(TRIGRAM_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt(key, (prefs.getInt(key, 0) + 1).coerceAtMost(10000)).apply()
    }

    private fun learnedNextWords(context: Context, previousTwoWords: List<String>, limit: Int): List<String> {
        if (previousTwoWords.size < 2) return emptyList()
        val prefix = previousTwoWords.takeLast(2).joinToString("|") { it.lowercase(Locale.ROOT).trim() } + "|"
        return context.getSharedPreferences(TRIGRAM_PREFS, Context.MODE_PRIVATE).all
            .filter { it.key.startsWith(prefix) && it.value is Int }
            .entries.sortedByDescending { it.value as Int }
            .take(limit).map { it.key.substringAfterLast("|") }
    }

    private fun learnedNextWords(context: Context, previousWord: String, limit: Int): List<String> {
        if (previousWord.isBlank()) return emptyList()
        val prefix = previousWord.lowercase(Locale.ROOT).trim() + "|"
        return context.getSharedPreferences(BIGRAM_PREFS, Context.MODE_PRIVATE).all
            .filter { it.key.startsWith(prefix) && it.value is Int }
            .entries.sortedByDescending { it.value as Int }
            .take(limit).map { it.key.substringAfter("|") }
    }

    fun topWords(context: Context, limit: Int = 3): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .filterValues { it is Int }
            .entries.sortedByDescending { it.value as Int }
            .take(limit).map { it.key }
    fun suggestions(context: Context, prefix: String, previousWord: String, limit: Int = 3, previousTwoWords: List<String> = emptyList()): List<String> {
        val common = mapOf(
            "i" to listOf("am", "will", "think", "know", "have", "can", "love"),
            "you" to listOf("are", "can", "will", "have", "know", "should"),
            "are" to listOf("you", "we", "they", "coming", "there", "doing"),
            "how" to listOf("are", "is", "was", "about", "much"),
            "what" to listOf("is", "are", "do", "about", "happened"),
            "thank" to listOf("you", "you so much"),
            "good" to listOf("morning", "night", "luck", "work", "one"),
            "see" to listOf("you", "this", "that", "later"),
            "will" to listOf("be", "do", "come", "try", "see"),
            "to" to listOf("the", "be", "do", "go", "you"),
            "the" to listOf("best", "same", "first", "next", "other"),
            "i'm" to listOf("going", "sorry", "here", "ready"),
            "can" to listOf("you", "we", "I", "do", "help"),
            "please" to listOf("help", "send", "check", "tell"),
            "not" to listOf("sure", "now", "working", "available"),
            "kya" to listOf("hai", "kar", "hua", "baat", "chahiye"),
            "kaise" to listOf("ho", "hain", "karna", "hua"),
            "main" to listOf("hoon", "kar", "nahi", "bhi", "ja", "raha"),
            "mujhe" to listOf("batao", "chahiye", "nahi", "lagta", "pata"),
            "aap" to listOf("kaise", "ho", "hain", "batao"),
            "tum" to listOf("kaise", "ho", "kya", "batao"),
            "bahut" to listOf("acha", "achha", "zyada", "sundar"),
            "me" to listOf("chu", "chus", "chhi", "kyazi"),
            "bi" to listOf("chu", "chus", "chhi"),
            "tohi" to listOf("chhi", "chu", "kyah"),
            "suh" to listOf("aasi", "chhi", "kar"),
            "kya" to listOf("chhi", "chu", "kar", "hai"),
            "chhi" to listOf("me", "tohi", "su", "as", "yi"),
            "chu" to listOf("me", "su", "tohi", "as"),
            "as" to listOf("chhi", "chu", "yi", "su"),
            "good" to listOf("morning", "night", "luck", "work", "one")
        )
        val dictionary = listOf(
            "about","after","again","all","also","always","amazing","and","any","are","around","ask","back","because","before","best","better","between","but","by","abhi","acha","achha","aap","agar","aisa","aise","aur","bas","bhi","bhai","bilkul","chahiye","dekho","dil","hai","hain","ham","hum","haan","ho","hona","hoga","hoon","iska","iske","kar","kara","kare","karen","karke","karna","karo","kaise","kahan","kyu","kyun","kya","lekin","log","love","main","mera","meri","mere","mujhe","nahi","nahin","naam","pata","phir","please","raha","rahe","rahi","sahi","sab","sirf","thik","theek","tum","tumhara","tumhe","wala","wali","yaar","ye","yeh","yahan","zara","zyada","chu","chus","chhi","kyah","kyazi","me","su","yi","tohi","aasi","as",
            "call","can","come","could","day","did","different","do","does","done","dont","each","even","every","feel","few","find","first","for","from","get","give","go","going","good","great"," had","happy","has","have","he","hello","help","here","hey","how","i","if","in","into","is","it","its","just","keep","know","last","later","learn","let","like","little","look","love","make","many","may","me","more","most","much","my","need","never","new","next","nice","no","not","now","of","off","on","one","only","or","other","our","out","over","people","please","right","same","say","see","send","she","should","since","so","some","something","still","sure","take","tell","than","thank","that","the","their","them","then","there","these","they","thing","think","this","time","to","today","together","too","try","two","up","us","use","very","want","was","way","we","well","were","what","when","where","which","who","why","will","with","work","would","yes","you","your"
        ).map { it.trim() }.filter { it.isNotEmpty() }
        val p = prefix.lowercase(Locale.ROOT)
        val previous = previousWord.lowercase(Locale.ROOT).trim()
        val learnedEnabled = context.getSharedPreferences("nexa_settings", Context.MODE_PRIVATE).getBoolean("local_learning_enabled", false)
        val contextWords = ((if (learnedEnabled) learnedNextWords(context, previousTwoWords, limit) else emptyList()) + (if (learnedEnabled) learnedNextWords(context, previous, limit) else emptyList()) + common[previous].orEmpty()).distinct()
        val learned = if (learnedEnabled) topWords(context, 80) else emptyList()
        val packWords = LanguagePackManager.installedWords(context)
        val candidates = if (p.isNotEmpty()) {
            PersonalDictionary.all(context) + learned + packWords + dictionary
        } else {
            contextWords + PersonalDictionary.all(context) + learned + packWords + listOf("I", "you", "the", "and", "is", "to", "for", "that", "with", "will", "can", "have")
        }
        return candidates.distinct().filter { candidate ->
            if (p.isNotEmpty()) candidate.startsWith(p, ignoreCase = true) && !candidate.equals(p, true)
            else !candidate.equals(previous, true)
        }.take(limit)
    }
    /** Conservative offline typo map; unknown words are never changed. */
    fun correctWord(word: String): String? {
        val corrections = mapOf(
            "teh" to "the", "taht" to "that", "thier" to "their",
            "dont" to "don't", "doesnt" to "doesn't", "isnt" to "isn't",
            "wont" to "won't", "cant" to "can't", "im" to "I'm",
            "ive" to "I've", "ill" to "I'll", "youre" to "you're",
            "ur" to "your", "recieve" to "receive", "definately" to "definitely",
            "becuase" to "because", "adress" to "address", "wierd" to "weird",
            "seperate" to "separate"
        )
        val fixed = corrections[word.lowercase(Locale.ROOT)] ?: return null
        return if (word.firstOrNull()?.isUpperCase() == true) fixed.replaceFirstChar { it.uppercase() } else fixed
    }
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        context.getSharedPreferences(BIGRAM_PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        context.getSharedPreferences(TRIGRAM_PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
