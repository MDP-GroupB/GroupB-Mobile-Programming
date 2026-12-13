package com.groupb.scpd.ui.proposal

import com.groupb.scpd.domain.proposal.ProposalRules
import org.junit.Assert.assertEquals
import org.junit.Test

class TextLimitTest {

    @Test fun `text under the limit is kept as typed`() {
        assertEquals("Intro to Robotics", limitLength("Intro to Robotics", ProposalRules.TITLE_MAX))
    }

    @Test fun `a pasted paragraph is cut to 100 characters`() {
        val paragraph = "a".repeat(250)
        assertEquals(100, limitLength(paragraph, ProposalRules.TITLE_MAX).length)
    }

    @Test fun `exactly 100 characters is allowed`() {
        val title = "b".repeat(100)
        assertEquals(title, limitLength(title, ProposalRules.TITLE_MAX))
    }

    @Test fun `boxes without a limit keep everything`() {
        val description = "c".repeat(5000)
        assertEquals(description, limitLength(description, null))
    }

    @Test fun `the counter shows characters used out of the limit`() {
        assertEquals("27 / 100", characterCounter(27, ProposalRules.TITLE_MAX))
    }

    @Test fun `at the limit the counter says the maximum is reached`() {
        assertEquals("100 / 100 · Maximum length reached", characterCounter(100, ProposalRules.TITLE_MAX))
    }
}
