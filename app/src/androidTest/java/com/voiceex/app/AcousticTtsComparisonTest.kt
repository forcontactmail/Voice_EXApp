package com.voiceex.app

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AcousticTtsComparisonTest {
    @Test
    fun synthesizesAndComparesCiteAndSite() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val initialization = CountDownLatch(1)
        val initializationStatus = AtomicInteger(TextToSpeech.ERROR)
        val textToSpeech = TextToSpeech(context) { status ->
            initializationStatus.set(status)
            initialization.countDown()
        }
        val pending = java.util.concurrent.ConcurrentHashMap<String, Synthesis>()
        try {
            assertTrue("TTS initialization timed out.", initialization.await(30, TimeUnit.SECONDS))
            assertEquals(TextToSpeech.SUCCESS, initializationStatus.get())
            assertTrue(
                "US English TTS is unavailable.",
                textToSpeech.setLanguage(Locale.US) >= TextToSpeech.LANG_AVAILABLE,
            )
            textToSpeech.setSpeechRate(1f)
            textToSpeech.setPitch(1f)
            textToSpeech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    finish(utteranceId, null)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    finish(utteranceId, "TTS synthesis was interrupted.")
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    finish(utteranceId, "TTS synthesis failed.")
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    finish(utteranceId, "TTS synthesis failed with code $errorCode.")
                }

                private fun finish(utteranceId: String?, error: String?) {
                    utteranceId?.let { id ->
                        pending[id]?.let { synthesis ->
                            synthesis.error.set(error)
                            synthesis.finished.countDown()
                        }
                    }
                }
            })

            val citeFirst = synthesize(textToSpeech, context, "cite", pending)
            val citeSecond = synthesize(textToSpeech, context, "cite", pending)
            val siteFirst = synthesize(textToSpeech, context, "site", pending)
            val siteSecond = synthesize(textToSpeech, context, "site", pending)

            logComparison("cite/cite", citeFirst, citeSecond)
            logComparison("site/site", siteFirst, siteSecond)
            logComparison("cite/site", citeFirst, siteFirst)
        } finally {
            textToSpeech.shutdown()
        }
    }

    private fun synthesize(
        textToSpeech: TextToSpeech,
        context: Context,
        text: String,
        pending: MutableMap<String, Synthesis>,
    ): PcmAudio {
        val file = File.createTempFile("voiceex-tts-test-", ".wav", context.cacheDir)
        val id = UUID.randomUUID().toString()
        val synthesis = Synthesis()
        pending[id] = synthesis
        try {
            assertTrue(
                "TTS rejected \"$text\".",
                textToSpeech.synthesizeToFile(text, Bundle(), file, id) != TextToSpeech.ERROR,
            )
            assertTrue("TTS timed out synthesizing \"$text\".", synthesis.finished.await(30, TimeUnit.SECONDS))
            assertTrue(synthesis.error.get().orEmpty(), synthesis.error.get() == null)
            return AcousticMatcher.readWav(file.readBytes())
        } finally {
            pending.remove(id)
            file.delete()
        }
    }

    private fun logComparison(label: String, first: PcmAudio, second: PcmAudio) {
        val samplesEqual = first.sampleRate == second.sampleRate && first.samples.contentEquals(second.samples)
        val distance = AcousticMatcher.distance(first, second)
        Log.i(
            TAG,
            "$label: samplesEqual=$samplesEqual, distance=${"%.6f".format(Locale.US, distance)}, " +
                "error=${"%.3f".format(Locale.US, AcousticMatcher.errorScore(distance))}",
        )
    }

    private class Synthesis {
        val finished = CountDownLatch(1)
        val error = AtomicReference<String?>(null)
    }

    private companion object {
        const val TAG = "AcousticTtsComparison"
    }
}
