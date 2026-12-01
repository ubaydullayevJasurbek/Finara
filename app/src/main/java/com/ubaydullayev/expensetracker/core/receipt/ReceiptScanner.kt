package com.ubaydullayev.expensetracker.core.receipt

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.ubaydullayev.expensetracker.domain.receipt.ReceiptData
import com.ubaydullayev.expensetracker.domain.receipt.ReceiptParser
import kotlinx.coroutines.tasks.await
import java.io.File

/**
 * Chek rasmidagi matnni ML Kit bilan telefonning o'zida o'qiydi (rasm hech qayerga yuborilmaydi)
 * va ReceiptParser orqali summa, sana va do'kon nomini ajratadi.
 * Lotin model: o'zbek (lotin) va ingliz cheklarini yaxshi o'qiydi; kirill harflarini o'qimaydi,
 * lekin raqamlar baribir topiladi.
 */
object ReceiptScanner {

    suspend fun read(context: Context, image: Uri): ReceiptData {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val input = InputImage.fromFilePath(context, image)
            val text = recognizer.process(input).await().text
            ReceiptParser.parse(text)
        } finally {
            recognizer.close()
        }
    }

    /** Kamera surati uchun vaqtinchalik fayl (har safar qayta yoziladi). */
    fun newPhotoUri(context: Context): Uri {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "receipt.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
