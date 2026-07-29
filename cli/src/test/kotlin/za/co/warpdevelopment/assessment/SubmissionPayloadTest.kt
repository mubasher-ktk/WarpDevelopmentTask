package za.co.warpdevelopment.assessment

import kotlin.test.Test
import kotlin.test.assertEquals

class SubmissionPayloadTest {
    @Test
    fun `escapes user supplied JSON values`() {
        val payload = SubmissionPayload("YWJj", "Mu\"hammad", "Rehman", "a\\b@example.com")

        assertEquals(
            """{"data":"YWJj","name":"Mu\"hammad","surname":"Rehman","email":"a\\b@example.com"}""",
            payload.toJson(),
        )
    }
}
