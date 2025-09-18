package com.example.safestarr.utils

import com.example.safestarr.R
import com.example.safestarr.dataModel.Category

object CategoryData {
    fun getCategories(): List<Category> {
        return listOf(
            Category("Racially Discriminatory Area", R.drawable.ic_racial_discrimination),
            Category("High Violent Crime", R.drawable.ic_violent_crime),
            Category("Car Jacking", R.drawable.ic_car_jacking),
            Category("Historical Sundown Towns", R.drawable.ic_sundown_town),
            Category("High Crime Areas", R.drawable.ic_high_crime),
            Category("Kidnappings", R.drawable.ic_kidnapping),
            Category("High Car Theft Area", R.drawable.ic_car_theft),
            Category("Registered Sex Offenders", R.drawable.sexsual_assult) // Fixed typo
        )
    }
}

