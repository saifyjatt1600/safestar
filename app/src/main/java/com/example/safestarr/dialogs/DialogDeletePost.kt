package com.example.safestarr.dialogs

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import com.example.safestarr.dataModel.Post
import com.example.safestarr.databinding.DialogDeletePostBinding
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class DialogDeletePost private constructor(
    private val post: Post,
    private val onPostDeleted: (String) -> Unit
) : DialogFragment() {

    private lateinit var binding: DialogDeletePostBinding
    private val db = FirebaseFirestore.getInstance()
    private val storage = FirebaseStorage.getInstance()
    private val TAG = "DialogDeletePost"

    companion object {
        private const val ARG_POST = "post"

        fun newInstance(post: Post, onPostDeleted: (String) -> Unit): DialogFragment {
            val args = Bundle().apply {
                putSerializable(ARG_POST, post)
            }
            return DialogDeletePost(post, onPostDeleted).apply {
                arguments = args
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = DialogDeletePostBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupClickListeners()
    }

    override fun onStart() {
        super.onStart()
        // Set transparent background, layout params, and clear dim effect
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
    }

    private fun setupClickListeners() {
        binding.cancelBtn.setOnClickListener {
            Log.d(TAG, "No clicked, dismissing dialog for post: ${post.postId}")
            dismiss()
        }

        binding.yesBtn.setOnClickListener {
            Log.d(TAG, "Yes clicked, deleting post: ${post.postId}")
            deletePost()
        }
    }

    private fun deletePost() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Delete comments
                val commentsQuery = db.collection("Comments").whereEqualTo("postId", post.postId)
                val commentsSnapshot = commentsQuery.get().await()
                for (document in commentsSnapshot.documents) {
                    document.reference.delete().await()
                    Log.d(TAG, "Deleted comment: ${document.id} for post: ${post.postId}")
                }

                // Delete post image from Storage if exists
                if (!post.imageUrl.isNullOrEmpty()) {
                    try {
                        val imageRef = storage.getReferenceFromUrl(post.imageUrl!!)
                        imageRef.delete().await()
                        Log.d(TAG, "Deleted image for post: ${post.postId}")
                    } catch (e: StorageException) {
                        if (e.httpResultCode == 404) {
                            Log.w(TAG, "Image not found for post: ${post.postId}, skipping deletion")
                        } else {
                            Log.e(TAG, "Failed to delete image for post: ${post.postId}", e)
                        }
                    }
                }

                // Delete post
                db.collection("Posts").document(post.postId).delete().await()
                Log.d(TAG, "Deleted post: ${post.postId}")

                // Notify adapter and dismiss dialog
                withContext(Dispatchers.Main) {
                    onPostDeleted(post.postId)
                    Toast.makeText(context, "Post deleted successfully", Toast.LENGTH_SHORT).show()
                    dismiss()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete post: ${post.postId}", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Failed to delete post", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}