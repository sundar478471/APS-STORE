package com.abiramipaperstores.inventory

import org.junit.Test
import org.junit.Assert.*

class EmailValidationUnitTest {

    private fun validateGmailEmail(email: String): String? {
        val trimmed = email.trim()
        if (trimmed.isBlank()) {
            return "Email address is required."
        }
        if (trimmed.any { it.isUpperCase() } || !trimmed.endsWith("@gmail.com")) {
            return "Please enter a valid lowercase @gmail.com address."
        }
        val parts = trimmed.split("@")
        if (parts.size != 2 || parts[0].isEmpty()) {
            return "Please enter a valid lowercase @gmail.com address."
        }
        return null // Valid
    }

    @Test
    fun validLowercaseGmailEmails_areAccepted() {
        assertNull(validateGmailEmail("user@gmail.com"))
        assertNull(validateGmailEmail("apsstock@gmail.com"))
        assertNull(validateGmailEmail("john.doe123@gmail.com"))
    }

    @Test
    fun uppercaseGmailEmails_areRejected() {
        assertEquals("Please enter a valid lowercase @gmail.com address.", validateGmailEmail("User@gmail.com"))
        assertEquals("Please enter a valid lowercase @gmail.com address.", validateGmailEmail("USER@gmail.com"))
        assertEquals("Please enter a valid lowercase @gmail.com address.", validateGmailEmail("user@GMAIL.COM"))
        assertEquals("Please enter a valid lowercase @gmail.com address.", validateGmailEmail("user@Gmail.com"))
    }

    @Test
    fun nonGmailDomains_areRejected() {
        assertEquals("Please enter a valid lowercase @gmail.com address.", validateGmailEmail("user@yahoo.com"))
        assertEquals("Please enter a valid lowercase @gmail.com address.", validateGmailEmail("user@outlook.com"))
        assertEquals("Please enter a valid lowercase @gmail.com address.", validateGmailEmail("student@kgkite.ac.in"))
    }
}

class IdempotencyUnitTest {
    private val submittedRequests = mutableSetOf<String>()

    private fun processTransaction(clientRequestId: String, quantity: Int): String {
        if (submittedRequests.contains(clientRequestId)) {
            return "DUPLICATE_IGNORED"
        }
        submittedRequests.add(clientRequestId)
        return "PROCESSED_SUCCESS"
    }

    @Test
    fun duplicateSubmissions_withSameClientRequestId_areIgnored() {
        val reqId = "REQ-12345"
        val res1 = processTransaction(reqId, 10)
        val res2 = processTransaction(reqId, 10) // retry / duplicate tap
        val res3 = processTransaction(reqId, 10) // another retry

        assertEquals("PROCESSED_SUCCESS", res1)
        assertEquals("DUPLICATE_IGNORED", res2)
        assertEquals("DUPLICATE_IGNORED", res3)
        assertEquals(1, submittedRequests.size)
    }

    @Test
    fun separateTransactions_withDifferentClientRequestIds_areAllowed() {
        val reqId1 = "REQ-001"
        val reqId2 = "REQ-002"

        val res1 = processTransaction(reqId1, 10)
        val res2 = processTransaction(reqId2, 10)

        assertEquals("PROCESSED_SUCCESS", res1)
        assertEquals("PROCESSED_SUCCESS", res2)
        assertEquals(2, submittedRequests.size)
    }
}
