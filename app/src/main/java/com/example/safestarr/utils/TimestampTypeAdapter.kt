package com.example.safestarr.utils

import com.google.firebase.Timestamp
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import java.text.SimpleDateFormat
import java.util.*

class TimestampTypeAdapter : TypeAdapter<Timestamp>() {
    private val dateFormats = listOf(
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US),
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US),
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    ).apply {
        forEach { it.timeZone = TimeZone.getTimeZone("UTC") }
    }

    override fun write(out: JsonWriter, value: Timestamp?) {
        if (value == null) {
            out.nullValue()
            return
        }
        val date = value.toDate()
        out.value(dateFormats[0].format(date))
    }

    override fun read(`in`: JsonReader): Timestamp? {
        if (`in`.peek() == com.google.gson.stream.JsonToken.NULL) {
            `in`.nextNull()
            return null
        }
        val dateStr = `in`.nextString()
        for (format in dateFormats) {
            try {
                val date = format.parse(dateStr)
                if (date != null) {
                    return Timestamp(date)
                }
            } catch (e: Exception) {
                // Try next format
            }
        }
        throw IllegalArgumentException("Cannot parse date string: $dateStr")
    }
}