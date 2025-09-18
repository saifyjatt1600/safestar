package com.example.safestarr.utils

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.example.safestarr.dataModel.User
import com.google.firebase.Timestamp
import com.google.gson.GsonBuilder
import com.google.gson.JsonSyntaxException

class SharedPref(context: Context) {

    internal val sharedPreferences: SharedPreferences =
        context.getSharedPreferences("MyData", Context.MODE_PRIVATE)
    private val gson = GsonBuilder()
        .registerTypeAdapter(Timestamp::class.java, TimestampTypeAdapter())
        .create()

    fun save(key: String?, value: String?) {
        sharedPreferences.edit {
            putString(key, value)
        }
    }

    fun get(key: String?): String? {
        return sharedPreferences.getString(key, null)
    }

    fun setBoolean(key: String?, value: Boolean) {
        sharedPreferences.edit {
            putBoolean(key, value)
        }
    }

    fun getBoolean(key: String?, default: Boolean = false): Boolean {
        return sharedPreferences.getBoolean(key, default)
    }

    fun saveUserProfile(user: User) {
        try {
            val json = gson.toJson(user)
            save("user", json)
            Log.d("SharedPref", "Saved user profile: $json")
        } catch (e: Exception) {
            Log.e("SharedPref", "Error saving user profile: $e")
        }
    }

    fun getUserProfile(): User? {
        try {
            val data = get("user")
            if (data.isNullOrEmpty()) {
                Log.w("SharedPref", "No user profile found in SharedPreferences")
                return null
            }
            Log.d("SharedPref", "Retrieved user profile JSON: $data")
            return gson.fromJson(data, User::class.java)
        } catch (e: JsonSyntaxException) {
            Log.e("SharedPref", "Error parsing user profile JSON: $e")
            Log.e("SharedPref", "Problematic JSON: ${get("user")}")
            // Clear invalid JSON to prevent repeated crashes
            sharedPreferences.edit {
                remove("user")
            }
            return null
        } catch (e: Exception) {
            Log.e("SharedPref", "Unexpected error retrieving user profile: $e")
            return null
        }
    }

    fun clearUserProfile() {
        sharedPreferences.edit {
            remove("user")
        }
    }

    fun clear() {
        sharedPreferences.edit {
            clear()
            // Explicitly ensure user profile, locations, and history are cleared
            remove("user")
            remove("HOME_LOCATION_NAME")
            remove("HOME_LOCATION_ADDRESS")
            remove("HOME_LOCATION_LATITUDE")
            remove("HOME_LOCATION_LONGITUDE")
            remove("WORK_LOCATION_NAME")
            remove("WORK_LOCATION_ADDRESS")
            remove("WORK_LOCATION_LATITUDE")
            remove("WORK_LOCATION_LONGITUDE")
            remove("location_history")
        }
    }

    private fun getLocationHistory(): List<String> {
        return sharedPreferences.getStringSet("location_history", emptySet())?.toList() ?: emptyList()
    }

    fun saveHomeLocation(name: String, address: String, latitude: Double, longitude: Double) {
        sharedPreferences.edit {
            putString("HOME_LOCATION_NAME", name)
            putString("HOME_LOCATION_ADDRESS", address)
            putFloat("HOME_LOCATION_LATITUDE", latitude.toFloat())
            putFloat("HOME_LOCATION_LONGITUDE", longitude.toFloat())
        }
    }

    fun saveWorkLocation(name: String, address: String, latitude: Double, longitude: Double) {
        sharedPreferences.edit {
            putString("WORK_LOCATION_NAME", name)
            putString("WORK_LOCATION_ADDRESS", address)
            putFloat("WORK_LOCATION_LATITUDE", latitude.toFloat())
            putFloat("WORK_LOCATION_LONGITUDE", longitude.toFloat())
        }
    }

    fun getHomeLocation(): Quad<String, String, Double, Double>? {
        val name = sharedPreferences.getString("HOME_LOCATION_NAME", null) ?: return null
        val address = sharedPreferences.getString("HOME_LOCATION_ADDRESS", null) ?: return null
        val latitude = sharedPreferences.getFloat("HOME_LOCATION_LATITUDE", 0f).toDouble()
        val longitude = sharedPreferences.getFloat("HOME_LOCATION_LONGITUDE", 0f).toDouble()
        return Quad(name, address, latitude, longitude)
    }

    fun getWorkLocation(): Quad<String, String, Double, Double>? {
        val name = sharedPreferences.getString("WORK_LOCATION_NAME", null) ?: return null
        val address = sharedPreferences.getString("WORK_LOCATION_ADDRESS", null) ?: return null
        val latitude = sharedPreferences.getFloat("WORK_LOCATION_LATITUDE", 0f).toDouble()
        val longitude = sharedPreferences.getFloat("WORK_LOCATION_LONGITUDE", 0f).toDouble()
        return Quad(name, address, latitude, longitude)
    }

    fun clearHomeLocation() {
        sharedPreferences.edit {
            remove("HOME_LOCATION_NAME")
            remove("HOME_LOCATION_ADDRESS")
            remove("HOME_LOCATION_LATITUDE")
            remove("HOME_LOCATION_LONGITUDE")
        }
    }

    fun clearWorkLocation() {
        sharedPreferences.edit {
            remove("WORK_LOCATION_NAME")
            remove("WORK_LOCATION_ADDRESS")
            remove("WORK_LOCATION_LATITUDE")
            remove("WORK_LOCATION_LONGITUDE")
        }
    }
}

data class Quad<out A, out B, out C, out D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)