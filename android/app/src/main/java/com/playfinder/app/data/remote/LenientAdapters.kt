package com.playfinder.app.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson

/**
 * Tolerant Moshi adapters for the LCSD open-data feed.
 *
 * The upstream feed is not type-stable: numeric columns sometimes arrive as
 * JSON strings ("200"), string columns sometimes arrive as JSON numbers,
 * and blank strings appear where a number is expected. With the strict
 * generated adapters a single such cell throws JsonDataException and the
 * whole refresh fails. These adapters coerce what they safely can and
 * yield null for the rest, so one bad cell never aborts a snapshot.
 */
class LenientStringAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): String? = when (reader.peek()) {
        JsonReader.Token.NULL -> reader.nextNull()
        JsonReader.Token.STRING -> reader.nextString()
        JsonReader.Token.NUMBER -> reader.nextString()
        JsonReader.Token.BOOLEAN -> reader.nextBoolean().toString()
        else -> {
            reader.skipValue()
            null
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: String?) {
        writer.value(value)
    }
}

class LenientDoubleAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): Double? = when (reader.peek()) {
        JsonReader.Token.NULL -> reader.nextNull()
        JsonReader.Token.NUMBER -> reader.nextDouble()
        JsonReader.Token.STRING -> reader.nextString().trim().toDoubleOrNull()
        else -> {
            reader.skipValue()
            null
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: Double?) {
        writer.value(value)
    }
}

class LenientIntAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): Int? = when (reader.peek()) {
        JsonReader.Token.NULL -> reader.nextNull()
        JsonReader.Token.NUMBER -> reader.nextDouble().toInt()
        JsonReader.Token.STRING -> {
            val text = reader.nextString().trim()
            text.toIntOrNull() ?: text.toDoubleOrNull()?.toInt()
        }
        else -> {
            reader.skipValue()
            null
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: Int?) {
        writer.value(value)
    }
}
