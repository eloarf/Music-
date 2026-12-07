package com.example.data.scanner

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File

sealed class PhysicalDeleteOutcome {
    data object Deleted : PhysicalDeleteOutcome()
    data class RequiresConfirmation(val intentSender: IntentSender) : PhysicalDeleteOutcome()
    data class Failed(val reason: String) : PhysicalDeleteOutcome()
}

object PhysicalFileDeleter {

    fun deleteSongFile(context: Context, audioUriString: String, sourceType: String): PhysicalDeleteOutcome {
        return runCatching {
            val uri = Uri.parse(audioUriString)
            when {
                uri.scheme.equals("file", ignoreCase = true) -> {
                    val file = File(uri.path.orEmpty())
                    if (!file.exists() || file.delete()) {
                        PhysicalDeleteOutcome.Deleted
                    } else {
                        PhysicalDeleteOutcome.Failed("Storage denied removing ${file.name}.")
                    }
                }
                sourceType == "SAF" && DocumentsContract.isDocumentUri(context, uri) -> {
                    val removed = DocumentsContract.deleteDocument(context.contentResolver, uri)
                    if (removed) {
                        PhysicalDeleteOutcome.Deleted
                    } else {
                        PhysicalDeleteOutcome.Failed("Document provider declined deletion.")
                    }
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                    PhysicalDeleteOutcome.RequiresConfirmation(pendingIntent.intentSender)
                }
                else -> {
                    try {
                        val rows = context.contentResolver.delete(uri, null, null)
                        if (rows > 0) {
                            PhysicalDeleteOutcome.Deleted
                        } else {
                            PhysicalDeleteOutcome.Failed("Audio file could not be removed from MediaStore.")
                        }
                    } catch (sec: SecurityException) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                            PhysicalDeleteOutcome.RequiresConfirmation(sec.userAction.actionIntent.intentSender)
                        } else {
                            PhysicalDeleteOutcome.Failed(sec.message ?: "Permission required to delete file.")
                        }
                    }
                }
            }
        }.getOrElse { err ->
            PhysicalDeleteOutcome.Failed(err.message ?: "Unable to delete audio file.")
        }
    }
}
