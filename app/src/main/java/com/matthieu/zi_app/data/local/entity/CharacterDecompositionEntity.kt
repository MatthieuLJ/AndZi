package com.matthieu.zi_app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "character_decomposition",
    indices = [
        Index(value = ["hanzi"], name = "index_char_decomp_hanzi")
    ]
)
data class CharacterDecompositionEntity(
    @PrimaryKey
    @ColumnInfo(name = "hanzi") val hanzi: String,
    @ColumnInfo(name = "type") val type: String,
    @ColumnInfo(name = "hint") val hint: String? = null,
    @ColumnInfo(name = "semantic") val semantic: String? = null,
    @ColumnInfo(name = "phonetic") val phonetic: String? = null,
    @ColumnInfo(name = "decomposition") val decomposition: String? = null,
    @ColumnInfo(name = "components") val components: String
)
