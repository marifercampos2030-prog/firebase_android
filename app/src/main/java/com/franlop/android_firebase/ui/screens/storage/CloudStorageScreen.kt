package com.franlop.android_firebase.ui.screens.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.transform.RoundedCornersTransformation
import com.franlop.android_firebase.utils.CloudStorageManager
import com.google.firebase.storage.StorageException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val FILE_PROVIDER_AUTHORITY = "com.franlop.android_firebase.provider"

private data class PendingPhoto(val file: File, val uri: Uri)

@Composable
fun CloudStorageScreen(storage: CloudStorageManager) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var gallery by remember(storage) { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember(storage) { mutableStateOf(true) }
    var isUploading by remember { mutableStateOf(false) }
    var errorMessage by remember(storage) { mutableStateOf<String?>(null) }
    var pendingPhoto by remember { mutableStateOf<PendingPhoto?>(null) }

    suspend fun refreshGallery() {
        isLoading = true
        errorMessage = null
        try {
            gallery = storage.getUserImages()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            errorMessage = storageErrorMessage(error)
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(storage) {
        refreshGallery()
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { photoTaken ->
        val photo = pendingPhoto
        pendingPhoto = null

        if (photoTaken && photo != null) {
            scope.launch {
                isUploading = true
                errorMessage = null
                try {
                    storage.uploadFile(photo.file.name, photo.uri)
                    Toast.makeText(context, "Foto cargada", Toast.LENGTH_SHORT).show()
                    refreshGallery()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    errorMessage = storageErrorMessage(error)
                    Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                } finally {
                    photo.file.delete()
                    isUploading = false
                }
            }
        } else {
            photo?.file?.delete()
            if (!photoTaken) {
                Toast.makeText(context, "No se tomó ninguna foto", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchCamera() {
        var imageFile: File? = null
        try {
            imageFile = context.createImageFile()
            val imageUri = FileProvider.getUriForFile(
                context,
                FILE_PROVIDER_AUTHORITY,
                imageFile
            )
            pendingPhoto = PendingPhoto(imageFile, imageUri)
            cameraLauncher.launch(imageUri)
        } catch (error: Exception) {
            imageFile?.delete()
            errorMessage = error.localizedMessage ?: "No se pudo abrir la cámara."
            Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, "Permiso de cámara denegado", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (!isUploading) {
                        val permissionGranted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED

                        if (permissionGranted) {
                            launchCamera()
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                }
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Agregar foto")
            }
        }
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading -> CircularProgressIndicator()

                errorMessage != null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(text = errorMessage.orEmpty())
                    Button(
                        onClick = {
                            scope.launch { refreshGallery() }
                        }
                    ) {
                        Text("Reintentar")
                    }
                }

                gallery.isEmpty() -> Text("Aún no hay fotos. Usa + para tomar una.")

                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(gallery.size) { index ->
                        CoilImage(
                            imageUrl = gallery[index],
                            contentDescription = "Foto ${index + 1}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }
    }
}

private fun storageErrorMessage(error: Exception): String {
    if (error !is StorageException) {
        return error.localizedMessage ?: "Ocurrió un error al acceder a Firebase Storage."
    }

    return when (error.errorCode) {
        StorageException.ERROR_BUCKET_NOT_FOUND ->
            "No existe el bucket de Firebase Storage. Créalo en Firebase Console."
        StorageException.ERROR_PROJECT_NOT_FOUND ->
            "No se encontró el proyecto de Firebase configurado para Storage."
        StorageException.ERROR_OBJECT_NOT_FOUND ->
            "Firebase Storage no encontró el bucket o la ruta solicitada. Verifica la configuración del bucket."
        StorageException.ERROR_NOT_AUTHENTICATED ->
            "Inicia sesión antes de acceder a tus fotos."
        StorageException.ERROR_NOT_AUTHORIZED ->
            "Las reglas de Firebase Storage no permiten esta operación."
        else -> error.localizedMessage ?: "Ocurrió un error al acceder a Firebase Storage."
    }
}

@Composable
fun CoilImage(
    imageUrl: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit
) {
    val painter = rememberAsyncImagePainter(
        ImageRequest.Builder(LocalContext.current)
            .data(imageUrl)
            .crossfade(true)
            .transformations(
                RoundedCornersTransformation(
                    topLeft = 20f,
                    topRight = 20f,
                    bottomLeft = 20f,
                    bottomRight = 20f
                )
            )
            .build()
    )

    Image(
        painter = painter,
        contentDescription = contentDescription,
        modifier = modifier.padding(6.dp),
        contentScale = contentScale
    )
}

fun Context.createImageFile(): File {
    val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val imageFileName = "JPEG_${timeStamp}_"
    val cacheDirectory = externalCacheDir ?: cacheDir

    return File.createTempFile(imageFileName, ".jpg", cacheDirectory)
}
