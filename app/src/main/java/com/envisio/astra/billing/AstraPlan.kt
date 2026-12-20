package com.envisio.astra.billing

data class AstraPlan(
    val code: String,
    val name: String,
    val description: String,
    val credits: Int,
    val durationDays: Int,
    val priceKes: Int
)

object AstraPlans {
    val all = listOf(
        AstraPlan("free_trial", "Free trial", "Try Astra before choosing a package.", 10, 30, 0),
        AstraPlan("student", "Student", "Focused study access for one month.", 100, 30, 299),
        AstraPlan("standard", "Standard", "More credits for regular study.", 500, 30, 999),
        AstraPlan("premium", "Premium", "High-volume access for intensive study.", 1500, 90, 1999)
    )
}
