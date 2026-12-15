package com.matthieu.zi_app

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class CharacterComponent(
    val glyph: String,
    val role: String, // "semantic", "phonetic", "ideographic", "component", "root"
    val pinyin: String? = null,
    val meaning: String? = null,
    val hint: String? = null,
    val baseRadical: String? = null
) : Parcelable

@Parcelize
data class CharacterDecomposition(
    val hanzi: String,
    val type: String, // "pictophonetic", "ideographic", "pictographic", "compound", "single"
    val hint: String? = null,
    val semantic: String? = null,
    val phonetic: String? = null,
    val decomposition: String? = null,
    val components: List<CharacterComponent> = emptyList()
) : Parcelable
