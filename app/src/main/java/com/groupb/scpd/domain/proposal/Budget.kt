package com.groupb.scpd.domain.proposal

import java.util.Locale
import kotlin.math.abs

/** EPF 6.0 sums: turns typed amounts into numbers and works out the totals. */
object Budget {
    /** The amount in RM, or null if it is not a number of 0 or more. Accepts "2860", "130.50" and "RM 2,860". */
    fun amount(text: String): Double? =
        text.trim()
            .replace(Regex("^(?i)rm\\s*"), "")   // an optional "RM" in front
            .replace(",", "")                    // thousands separators
            .toDoubleOrNull()
            ?.takeIf { it >= 0 && it.isFinite() }

    /** A line is complete when it has a description and a valid amount. */
    fun isComplete(row: BudgetRow): Boolean = row.description.isNotBlank() && amount(row.amount) != null

    fun total(rows: List<BudgetRow>): Double = rows.sumOf { amount(it.amount) ?: 0.0 }

    /** Total income minus total expenses. Negative means a loss. */
    fun profitOrLoss(d: EpfDetails): Double = total(d.income) - total(d.expenses)

    /** e.g. "RM 2,860.00" or "-RM 3,427.00", as on the EPF sample. */
    fun formatRm(value: Double): String =
        (if (value < 0) "-RM " else "RM ") + String.format(Locale.US, "%,.2f", abs(value))
}