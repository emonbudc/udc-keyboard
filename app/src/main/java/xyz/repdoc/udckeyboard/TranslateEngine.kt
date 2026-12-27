package xyz.repdoc.udckeyboard

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

/**
 * Real-time translation (v0.7.0, owner order: the small model).
 * Google ML Kit on-device Translation, Bengali ⇄ English only.
 *
 * The Bengali language pack (about 30 MB) downloads once, only when
 * the user taps Download; after that translation runs fully on the
 * device and the typed text is not sent anywhere by this app.
 * ML Kit itself may contact Google for model updates and sends
 * performance/utilisation metrics, per the ML Kit Terms of Service —
 * disclosed in Credits and the README, not hidden.
 */
class TranslateEngine {

    private var bnToEn: Translator? = null
    private var enToBn: Translator? = null

    private fun translator(banglaToEnglish: Boolean): Translator {
        return if (banglaToEnglish) {
            bnToEn ?: Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.BENGALI)
                    .setTargetLanguage(TranslateLanguage.ENGLISH)
                    .build()
            ).also { bnToEn = it }
        } else {
            enToBn ?: Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.ENGLISH)
                    .setTargetLanguage(TranslateLanguage.BENGALI)
                    .build()
            ).also { enToBn = it }
        }
    }

    /** True when the Bengali pack is already on the device. */
    fun checkPackDownloaded(onResult: (Boolean) -> Unit) {
        RemoteModelManager.getInstance()
            .getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { models ->
                onResult(models.any { it.language == TranslateLanguage.BENGALI })
            }
            .addOnFailureListener { onResult(false) }
    }

    /**
     * Download the pack. The user tapped Download explicitly, so no
     * Wi-Fi-only condition is forced (the UI recommends Wi-Fi);
     * forcing Wi-Fi would leave mobile-data users stuck forever.
     */
    fun downloadPack(onResult: (Boolean) -> Unit) {
        val conditions = DownloadConditions.Builder().build()
        translator(true).downloadModelIfNeeded(conditions)
            .addOnSuccessListener { onResult(true) }
            .addOnFailureListener { onResult(false) }
    }

    /** Delete the Bengali pack from the device (settings). */
    fun deletePack(onResult: (Boolean) -> Unit) {
        val model = TranslateRemoteModel.Builder(TranslateLanguage.BENGALI).build()
        RemoteModelManager.getInstance().deleteDownloadedModel(model)
            .addOnSuccessListener { onResult(true) }
            .addOnFailureListener { onResult(false) }
    }

    fun translate(
        banglaToEnglish: Boolean,
        text: String,
        onResult: (String?) -> Unit
    ) {
        translator(banglaToEnglish).translate(text)
            .addOnSuccessListener { onResult(it) }
            .addOnFailureListener { onResult(null) }
    }

    fun close() {
        bnToEn?.close()
        enToBn?.close()
        bnToEn = null
        enToBn = null
    }
}
