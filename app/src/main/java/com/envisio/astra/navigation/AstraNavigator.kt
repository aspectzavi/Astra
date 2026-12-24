package com.envisio.astra.navigation

import android.content.Context
import android.content.Intent
import com.envisio.astra.AboutActivity
import com.envisio.astra.ProfileActivity
import com.envisio.astra.SettingsActivity
import com.envisio.astra.books.BooksActivity
import com.envisio.astra.history.HistoryActivity
import com.envisio.astra.payments.PaymentActivity
import com.envisio.astra.dictionary.DictionaryActivity
import com.envisio.astra.audiobooks.AudioBooksActivity
import com.envisio.astra.research.ResearchActivity
import com.envisio.astra.research.WikipediaActivity

/** Single route boundary for the app. Screens can be migrated to Compose
 * navigation later without changing every drawer/button callback. */
sealed interface AstraRoute {
    data object Settings : AstraRoute
    data object Profile : AstraRoute
    data object About : AstraRoute
    data object History : AstraRoute
    data object Books : AstraRoute
    data object Dictionary : AstraRoute
    data object AudioBooks : AstraRoute
    data object Research : AstraRoute
    data object Wikipedia : AstraRoute
    data class Payments(val email: String) : AstraRoute
}

class AstraNavigator(private val context: Context) {
    var currentEmail: String = ""

    fun open(route: AstraRoute) {
        val intent = when (route) {
            AstraRoute.Settings -> Intent(context, SettingsActivity::class.java)
            AstraRoute.Profile -> Intent(context, ProfileActivity::class.java)
                .putExtra(ProfileActivity.EXTRA_EMAIL, currentEmail)
            AstraRoute.About -> Intent(context, AboutActivity::class.java)
            AstraRoute.History -> Intent(context, HistoryActivity::class.java)
            AstraRoute.Books -> Intent(context, BooksActivity::class.java)
            AstraRoute.Dictionary -> Intent(context, DictionaryActivity::class.java)
            AstraRoute.AudioBooks -> Intent(context, AudioBooksActivity::class.java)
            AstraRoute.Research -> Intent(context, ResearchActivity::class.java)
            AstraRoute.Wikipedia -> Intent(context, WikipediaActivity::class.java)
            is AstraRoute.Payments -> Intent(context, PaymentActivity::class.java)
                .putExtra(PaymentActivity.EXTRA_EMAIL, route.email)
        }
        context.startActivity(intent)
    }
}
