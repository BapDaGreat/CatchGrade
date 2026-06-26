package com.example.tunafinal2

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView

class HistoryAdapter(
    private val historyList: List<HistoryItem>,
    private val onItemClicked: (HistoryItem) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    // This grabs the ImageView from our item_history.xml
    class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivThumbnail: ImageView = itemView.findViewById(R.id.ivThumbnail)
    }

    // This creates the visual view for the item
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history, parent, false)
        return HistoryViewHolder(view)
    }

    // This binds the data (the image) to the view, and sets up the click action
    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val currentItem = historyList[position]

        // Show the small thumbnail
        holder.ivThumbnail.setImageBitmap(currentItem.bitmap)

        // When the thumbnail is clicked, send the data back to MainActivity
        holder.itemView.setOnClickListener {
            onItemClicked(currentItem)
        }
    }

    // Tells the list how many items it has
    override fun getItemCount(): Int {
        return historyList.size
    }
}
