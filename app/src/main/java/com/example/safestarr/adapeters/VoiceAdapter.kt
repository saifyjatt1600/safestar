package com.example.safestarr.adapeters

import android.media.MediaPlayer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.safestarr.R
import com.example.safestarr.databinding.ListItemVoiceBinding

data class VoiceItem(val name: String, val fileName: String, val description: String? = null)

class VoiceAdapter(
    private val voiceList: List<VoiceItem>,
    private val onPlayClicked: (VoiceItem) -> Unit
) : RecyclerView.Adapter<VoiceAdapter.VoiceViewHolder>() {

    private var selectedPosition = -1
    private var mediaPlayer: MediaPlayer? = null

    inner class VoiceViewHolder(val binding: ListItemVoiceBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VoiceViewHolder {
        val binding = ListItemVoiceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VoiceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: VoiceViewHolder, position: Int) {
        val binding = holder.binding
        val voiceItem = voiceList[position]

        binding.VoiceName.text = voiceItem.name
        if (voiceItem.description.isNullOrEmpty()) {
            binding.VoiceDescription.visibility = View.GONE
        } else {
            binding.VoiceDescription.visibility = View.VISIBLE
            binding.VoiceDescription.text = voiceItem.description
        }
        binding.radioBtn.isChecked = position == selectedPosition

        binding.radioBtn.setOnClickListener {
            val previousSelected = selectedPosition
            selectedPosition = holder.adapterPosition

            notifyItemChanged(previousSelected)
            notifyItemChanged(selectedPosition)

            // Play tone for 1 second
            playTone(binding.root, voiceItem.fileName)
            onPlayClicked(voiceItem)
        }
    }

    private fun playTone(view: View, fileName: String) {
        try {
            // Release any existing MediaPlayer
            mediaPlayer?.release()
            mediaPlayer = null

            // Get resource ID for the tone
            val resId = when (fileName) {
                "voice1.mp3" -> R.raw.candy
                "voice2.mp3" -> R.raw.happ_unbeat
                "voice3.mp3" -> R.raw.fm_freemusic_happy
                else -> return
            }

            mediaPlayer = MediaPlayer.create(view.context, resId)
            mediaPlayer?.start()

            // Stop after 1 second
            view.postDelayed({
                mediaPlayer?.stop()
                mediaPlayer?.release()
                mediaPlayer = null
            }, 1000)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        // Release MediaPlayer when adapter is detached
        mediaPlayer?.release()
        mediaPlayer = null
    }

    override fun getItemCount(): Int = voiceList.size
}