package com.franlop.android_firebase.utils

import android.content.Context
import android.net.Uri
import com.google.firebase.Firebase
import com.google.firebase.storage.StorageReference
import com.google.firebase.storage.storage
import kotlinx.coroutines.tasks.await

class CloudStorageManager(context: Context) {
    private val storage = Firebase.storage
    private val authManager = AuthManager(context)

    fun getStorageReference(): StorageReference {
        val userId = requireNotNull(authManager.getCurrentUser()?.uid) {
            "Debes iniciar sesión para acceder a tus fotos."
        }

        return storage.reference
            .child("photos")
            .child(userId)
    }

    suspend fun uploadFile(fileName: String, filePath: Uri) {
        getStorageReference()
            .child(fileName)
            .putFile(filePath)
            .await()
    }

    suspend fun getUserImages(): List<String> {
        val result = getStorageReference().listAll().await()
        return result.items.map { item -> item.downloadUrl.await().toString() }
    }
}
