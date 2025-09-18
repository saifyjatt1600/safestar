package com.example.safestarr.adapeters

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.TextView
import com.example.safestarr.R


class SpinnerCategoryAdapter(

    context: Context, private val items: List<String>,
    private var selectedPosition: Int = -1
) :
    ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, items) {

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = super.getView(position, convertView, parent)
        val textView = view.findViewById<TextView>(android.R.id.text1)

        if (position == 0) {
            textView.setTextColor(Color.GRAY)
        } else {
            textView.setTextColor(Color.BLACK)
        }

        return view
    }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
        val inflater = LayoutInflater.from(context)
        val view = inflater.inflate(R.layout.custom_spinner_drop_down, parent, false)

        val textView = view.findViewById<TextView>(R.id.tvItem)
        val icon = view.findViewById<ImageView>(R.id.imgIcon)

        textView.text = items[position]

        if (position == selectedPosition) {
            icon.visibility = View.VISIBLE
        } else {
            icon.visibility = View.GONE
        }

        return view
    }


    fun setSelectedPosition(position: Int) {
        selectedPosition = position
        notifyDataSetChanged()
    }
}
