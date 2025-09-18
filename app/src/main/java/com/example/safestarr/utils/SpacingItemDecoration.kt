package com.example.safestarr.utils

import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.RecyclerView

class SpacingItemDecoration(private val spacing: Int, f: Float) : RecyclerView.ItemDecoration() {
    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State
    ) {
        val position = parent.getChildAdapterPosition(view)
        val spanCount = 2
        val column = position % spanCount

        outRect.left = if (column == 0) spacing else spacing / 2
        outRect.right = if (column == 1) spacing else spacing / 2

        outRect.top = spacing
        outRect.bottom = spacing
    }
}
