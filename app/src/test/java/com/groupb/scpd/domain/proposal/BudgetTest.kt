package com.groupb.scpd.domain.proposal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BudgetTest {

    @Test fun `amounts are read with or without RM and commas`() {
        assertEquals(2860.0, Budget.amount("2860")!!, 0.001)
        assertEquals(2860.5, Budget.amount("RM 2,860.50")!!, 0.001)
        assertEquals(0.0, Budget.amount("0")!!, 0.001)
    }

    @Test fun `text and negative amounts are not valid`() {
        assertNull(Budget.amount("abc"))
        assertNull(Budget.amount("-5"))
        assertNull(Budget.amount(""))
    }

    @Test fun `totals and loss match the EPF sample`() {
        // From the Robotics Club EPF: no income, RM 2860 + RM 567 expenses -> loss of RM 3,427.00
        val d = EpfDetails(expenses = listOf(BudgetRow("Team registration", "2860"), BudgetRow("Petrol", "RM 567")))
        assertEquals(3427.0, Budget.total(d.expenses), 0.001)
        assertEquals(-3427.0, Budget.profitOrLoss(d), 0.001)
        assertEquals("-RM 3,427.00", Budget.formatRm(Budget.profitOrLoss(d)))
    }
}