package com.envisio.astra

import android.content.Context
import com.envisio.astra.ai.NvidiaAiClient
import com.envisio.astra.capture.MediaProjectionController
import com.envisio.astra.capture.ScreenCaptureProcessor
import com.envisio.astra.core.config.AppConfig
import com.envisio.astra.core.network.KtorClientFactory
import com.envisio.astra.data.repository.AiRepositoryImpl
import com.envisio.astra.domain.repository.AiRepository
import com.envisio.astra.domain.usecase.AnswerScreenTextUseCase
import com.envisio.astra.ocr.TextRecognitionProcessor
import com.envisio.astra.pdf.PdfDocumentProcessor
import com.envisio.astra.pdf.StudyImageProcessor
import com.envisio.astra.payments.PaystackPaymentClient
import com.envisio.astra.core.update.UpdateChecker
import com.envisio.astra.billing.AccessClient
import com.envisio.astra.history.StudyHistoryClient
import com.envisio.astra.referral.ReferralClient
import com.envisio.astra.profile.ProfileClient
import com.envisio.astra.books.BooksClient
import com.envisio.astra.dictionary.DictionaryClient
import com.envisio.astra.audiobooks.AudioBooksClient
import com.envisio.astra.audiobooks.InternetArchiveAudioClient
import com.envisio.astra.research.OpenAlexClient
import com.envisio.astra.research.CrossrefClient
import com.envisio.astra.research.WikimediaClient
import com.envisio.astra.research.TriviaClient
import com.envisio.astra.study.AstraStudyRoomDatabase
import com.envisio.astra.study.StudyRepository
import com.envisio.astra.analytics.AppEventTracker
import io.ktor.client.HttpClient

class AstraContainer(private val context: Context) {

    val studyRepository: StudyRepository by lazy {
        StudyRepository(context, AstraStudyRoomDatabase.create(context))
    }

    val appConfig: AppConfig by lazy {
        AppConfig(context)
    }

    val httpClient: HttpClient by lazy {
        KtorClientFactory.create(appConfig)
    }

    val eventTracker: AppEventTracker by lazy { AppEventTracker(httpClient) }

    val nvidiaAiClient: NvidiaAiClient by lazy {
        NvidiaAiClient(httpClient, appConfig, eventTracker)
    }

    val aiRepository: AiRepository by lazy {
        AiRepositoryImpl(nvidiaAiClient)
    }

    val answerScreenTextUseCase: AnswerScreenTextUseCase by lazy {
        AnswerScreenTextUseCase(aiRepository)
    }

    val mediaProjectionController: MediaProjectionController by lazy {
        MediaProjectionController(context)
    }

    val screenCaptureProcessor: ScreenCaptureProcessor by lazy {
        ScreenCaptureProcessor(context, mediaProjectionController)
    }

    val ocrProcessor: TextRecognitionProcessor by lazy {
        TextRecognitionProcessor(appConfig)
    }

    val pdfDocumentProcessor: PdfDocumentProcessor by lazy {
        PdfDocumentProcessor(context, ocrProcessor)
    }

    val studyImageProcessor: StudyImageProcessor by lazy {
        StudyImageProcessor(ocrProcessor)
    }

    val paystackPaymentClient: PaystackPaymentClient by lazy {
        PaystackPaymentClient(httpClient, eventTracker)
    }

    val updateChecker: UpdateChecker by lazy {
        UpdateChecker(httpClient)
    }

    val accessClient: AccessClient by lazy {
        AccessClient(httpClient, eventTracker)
    }

    val studyHistoryClient: StudyHistoryClient by lazy {
        StudyHistoryClient(httpClient)
    }

    val referralClient: ReferralClient by lazy {
        ReferralClient(httpClient)
    }

    val profileClient: ProfileClient by lazy {
        ProfileClient(httpClient)
    }

    val booksClient: BooksClient by lazy {
        BooksClient(httpClient)
    }

    val dictionaryClient: DictionaryClient by lazy { DictionaryClient(httpClient) }

    val audioBooksClient: AudioBooksClient by lazy { AudioBooksClient(httpClient) }

    val internetArchiveAudioClient: InternetArchiveAudioClient by lazy { InternetArchiveAudioClient(httpClient) }

    val openAlexClient: OpenAlexClient by lazy { OpenAlexClient(httpClient) }

    val crossrefClient: CrossrefClient by lazy { CrossrefClient(httpClient) }

    val wikimediaClient: WikimediaClient by lazy { WikimediaClient(httpClient) }

    val triviaClient: TriviaClient by lazy { TriviaClient(httpClient) }
}
