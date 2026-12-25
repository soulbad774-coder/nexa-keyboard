package com.nexa.keyboard

import android.content.Context
import java.util.Locale

/**
 * Small bundled offline starter dictionaries.
 * These are suggestion word lists, not translation models or complete language packs.
 */
object LanguagePackManager {
    data class Pack(val id: String, val title: String, val description: String, val words: List<String>)

    private val packs = listOf(
        Pack(
            "en_in_starter",
            "English (India) starter dictionary",
            "Common English words for offline typing suggestions.",
            listOf(
                "a","about","after","again","all","also","always","am","an","and","any","are","as","ask","at",
                "back","because","been","before","being","best","better","between","but","by","can","come",
                "could","day","did","do","does","doing","done","each","even","every","feel","find","first",
                "for","from","get","give","go","going","good","great","had","has","have","he","hello","help",
                "her","here","hey","him","his","how","i","if","in","into","is","it","its","just","know",
                "like","make","many","may","me","more","most","much","my","need","never","new","next","nice",
                "no","not","now","of","on","one","only","or","other","our","out","people","please","right",
                "same","say","see","she","should","so","some","still","sure","take","tell","than","thank",
                "that","the","their","them","then","there","these","they","thing","think","this","time","to",
                "today","too","try","up","us","use","very","want","was","way","we","well","were","what","when",
                "where","which","who","why","will","with","work","would","yes","you","your"
            )
        ),
        Pack(
            "hinglish_roman_starter",
            "Hinglish (Roman) starter dictionary",
            "Common Roman Hinglish words and everyday phrases for offline suggestions.",
            listOf(
                "abhi","acha","achha","aap","agar","aisa","aise","aur","bas","batao","bhai","bilkul",
                "chahiye","dekho","dil","hai","hain","ham","haan","ho","hona","hoga","hoon","iska","iske",
                "kar","kara","kare","karen","karke","karna","karo","kaise","kahan","kyu","kyun","kya",
                "lekin","log","main","mera","meri","mere","mujhe","nahi","nahin","naam","pata","phir",
                "raha","rahe","rahi","sahi","sab","sirf","thik","theek","tum","tumhara","tumhe","wala",
                "wali","yaar","ye","yeh","yahan","zara","zyada","kal","kyunki","matlab","mil","mile",
                "milega","please","sorry","shukriya","thanks","theek hai","koi","kaam","karunga","karungi"
            )
        )
    )

    fun all(): List<Pack> = packs

    fun isInstalled(context: Context, id: String): Boolean =
        context.getSharedPreferences("nexa_language_packs", Context.MODE_PRIVATE)
            .getBoolean(id, false)

    fun setInstalled(context: Context, id: String, installed: Boolean): Boolean {
        if (packs.none { it.id == id }) return false
        context.getSharedPreferences("nexa_language_packs", Context.MODE_PRIVATE)
            .edit().putBoolean(id, installed).apply()
        return true
    }

    fun installedWords(context: Context): List<String> {
        val prefs = context.getSharedPreferences("nexa_language_packs", Context.MODE_PRIVATE)
        return packs.asSequence()
            .filter { prefs.getBoolean(it.id, false) }
            .flatMap { it.words.asSequence() }
            .map { it.lowercase(Locale.ROOT) }
            .distinct()
            .toList()
    }
}
