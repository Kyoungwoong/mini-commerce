package com.minicommerce.commerce.order

import com.minicommerce.commerce.order.domain.MemberNotFoundException
import com.minicommerce.commerce.order.domain.MemberServiceUnavailableException
import com.minicommerce.commerce.order.infrastructure.MemberClient
import com.minicommerce.commerce.order.infrastructure.MemberClientConfig
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withException
import org.springframework.test.web.client.response.MockRestResponseCreators.withServerError
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.net.ConnectException
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.time.Duration

/**
 * How member-service HTTP results are translated for Order.
 * 404 means "the member does not exist"; everything else that fails means "we could not find out".
 */
class MemberClientTest {

    private val restClientBuilder = RestClient.builder().baseUrl(BASE_URL)
    private val server = MockRestServiceServer.bindTo(restClientBuilder).build()
    private val memberClient = MemberClient(restClientBuilder.build())

    @Test
    fun `member 200 means the member exists`() {
        expectMemberLookup().andRespond(
            withSuccess("""{"success":true,"data":{"memberId":1}}""", MediaType.APPLICATION_JSON),
        )

        assertDoesNotThrow { memberClient.verifyMemberExists(1) }
        server.verify()
    }

    @Test
    fun `member 404 with MEMBER_NOT_FOUND is mapped to member not found`() {
        expectMemberLookup().andRespond(
            withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"success":false,"data":null,"error":{"code":"MEMBER_NOT_FOUND","message":"Member was not found."}}"""),
        )

        assertThrows<MemberNotFoundException> { memberClient.verifyMemberExists(1) }
    }

    @Test
    fun `404 without MEMBER_NOT_FOUND, such as a wrong URL, is mapped to service unavailable`() {
        expectMemberLookup().andRespond(
            withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.TEXT_HTML)
                .body("<html>Whitelabel Error Page</html>"),
        )

        assertThrows<MemberServiceUnavailableException> { memberClient.verifyMemberExists(1) }
    }

    @Test
    fun `member service 5xx is mapped to service unavailable, not member not found`() {
        expectMemberLookup().andRespond(withServerError())

        assertThrows<MemberServiceUnavailableException> { memberClient.verifyMemberExists(1) }
    }

    @Test
    fun `read timeout is mapped to service unavailable`() {
        expectMemberLookup().andRespond(withException(SocketTimeoutException("Read timed out")))

        assertThrows<MemberServiceUnavailableException> { memberClient.verifyMemberExists(1) }
    }

    @Test
    fun `connection failure is mapped to service unavailable`() {
        expectMemberLookup().andRespond(withException(ConnectException("Connection refused")))

        assertThrows<MemberServiceUnavailableException> { memberClient.verifyMemberExists(1) }
    }

    @Test
    fun `real connection to a port with no server is mapped to service unavailable`() {
        // A real socket, no mock: reserve a free port, close it, then call it.
        val closedPort = ServerSocket(0).use { it.localPort }
        val restClient = MemberClientConfig().memberRestClient(
            baseUrl = "http://localhost:$closedPort",
            connectTimeout = Duration.ofSeconds(1),
            readTimeout = Duration.ofSeconds(1),
        )

        assertThrows<MemberServiceUnavailableException> { MemberClient(restClient).verifyMemberExists(1) }
    }

    private fun expectMemberLookup() = server.expect(requestTo("$BASE_URL/api/v1/members/1"))
        .andExpect(method(HttpMethod.GET))

    companion object {
        private const val BASE_URL = "http://member-service.test"
    }
}
