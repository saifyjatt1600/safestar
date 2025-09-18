package com.example.safestarr.utils

import com.example.safestarr.R
import com.example.safestarr.dataModel.Category

object CategoryMarkersData {
    fun getCategories(): List<Category> {
        return listOf(
            Category("Racially Discriminatory Area", R.drawable.racially_discrimnatory_area_marker),
            Category("High Violent Crime", R.drawable.ic_high_violent_marker),
            Category("Car Jacking", R.drawable.ic_car_jacking_marker),
            Category("Historical Sundown Towns", R.drawable.ic_historical_town_marker),
            Category("High Crime Areas", R.drawable.ic_high_crime_area_marker),
            Category("Kidnappings", R.drawable.ic_kidnapping_marker),
            Category("High Car Theft Area", R.drawable.ic_car_theft_marker),
            Category("Registered Sex Offenders", R.drawable.ic_sexual_assualt_marker)
        )
    }
}