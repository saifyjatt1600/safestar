package com.example.safestarr.bottomSheets

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.R
import com.example.safestarr.adapeters.CategoriesAdapter
import com.example.safestarr.dataModel.MyUnsafeLocation
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase

class CategoriesBottomSheet : BottomSheetDialogFragment() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var locationName: TextView
    private lateinit var itemEmpty: TextView
    private val db = Firebase.firestore
    private val unsafeLocationsRef = db.collection("unsafeLocations")
    private var category: String? = null

    companion object {
        const val TAG = "CategoriesBottomSheet"
        private const val ARG_CATEGORY = "category"

        fun newInstance(category: String): CategoriesBottomSheet {
            val fragment = CategoriesBottomSheet()
            val args = Bundle()
            args.putString(ARG_CATEGORY, category)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        category = arguments?.getString(ARG_CATEGORY)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.bs_categories, container, false)

        // Initialize views
        recyclerView = view.findViewById(R.id.recyclerView)
        locationName = view.findViewById(R.id.locationName)
        itemEmpty = view.findViewById(R.id.itemEmpty)

        // Set up recycler view
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.setHasFixedSize(true)

        // Set location name (you can customize this based on category)
        locationName.text = category

        // Fetch and display unsafe locations for the selected category
        fetchUnsafeLocations()

        return view
    }

    private fun fetchUnsafeLocations() {
        category?.let { selectedCategory ->
            unsafeLocationsRef
                .whereEqualTo("category", selectedCategory)
                .get()
                .addOnSuccessListener { documents ->
                    val locations = documents.toObjects(MyUnsafeLocation::class.java)
                    if (locations.isEmpty()) {
                        recyclerView.visibility = View.GONE
                        itemEmpty.visibility = View.VISIBLE
                    } else {
                        recyclerView.visibility = View.VISIBLE
                        itemEmpty.visibility = View.GONE
                        recyclerView.adapter = CategoriesAdapter(locations)
                    }
                }
                .addOnFailureListener { e ->
                    recyclerView.visibility = View.GONE
                    itemEmpty.visibility = View.VISIBLE
                    itemEmpty.text = "Failed to load locations"
                    Toast.makeText(context, "Failed to load locations: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }
}