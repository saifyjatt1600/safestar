package com.example.safestarr.adapeters

import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.safestarr.R
import com.google.firebase.firestore.DocumentSnapshot

class EmergencyContactsAdapter(
    private var contacts: List<DocumentSnapshot>,
    private val onDeleteClicked: (String) -> Unit
) : RecyclerView.Adapter<EmergencyContactsAdapter.ContactViewHolder>() {

    class ContactViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtName: TextView = view.findViewById(R.id.txtName)
        val txtEmail: TextView = view.findViewById(R.id.txtEmail)
        val btnDelete: Button = view.findViewById(R.id.btnDelete)
        val imgProfile: ImageView = view.findViewById(R.id.ivContact)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_contacts, parent, false)
        return ContactViewHolder(view)
    }

    override fun getItemCount(): Int = contacts.size

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        val userDoc = contacts[position]
        val name = userDoc.getString("fullName") ?: userDoc.getString("name") ?: "Unknown"
        val email = userDoc.getString("email") ?: "N/A"
        val photoUrl = userDoc.getString("photoUrl") ?: userDoc.getString("imageUrl")

        holder.txtName.text = name
        holder.txtEmail.text = email

        Log.d("ContactAdapter", "Name: $name")
        Log.d("ContactAdapter", "Photo URL: $photoUrl")

        Glide.with(holder.itemView.context)
            .load(photoUrl)
            .circleCrop()
            .placeholder(R.drawable.ic_person_placeholder)
            .error(R.drawable.ic_person_placeholder)
            .into(holder.imgProfile)

        holder.btnDelete.setOnClickListener {
            userDoc.id?.let { id -> onDeleteClicked(id) }
        }
    }

    fun updateList(newList: List<DocumentSnapshot>) {
        contacts = newList
        notifyDataSetChanged()
    }
}
