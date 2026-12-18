package com.minicommerce.commerce.order.infrastructure

import com.minicommerce.commerce.order.domain.MemberNotFoundException
import com.minicommerce.commerce.order.domain.MemberServiceUnavailableException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException

/**
 * Asks member-service over HTTP whether a member exists.
 * This replaced the in-process MemberRepository.existsById() call when Member was extracted.
 */
@Component
class MemberClient(
    @Qualifier("memberRestClient") private val restClient: RestClient,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun verifyMemberExists(memberId: Long) {
        try {
            restClient.get()
                .uri("/api/v1/members/{memberId}", memberId)
                .retrieve()
                .toBodilessEntity()
        } catch (exception: HttpClientErrorException.NotFound) {
            if (isMemberNotFound(exception)) {
                throw MemberNotFoundException()
            }
            // A 404 without MEMBER_NOT_FOUND means we hit the wrong URL or route, not a missing member.
            log.warn("member-service returned 404 without MEMBER_NOT_FOUND. memberId={}, body={}", memberId, exception.responseBodyAsString)
            throw MemberServiceUnavailableException(exception)
        } catch (exception: RestClientException) {
            // Connection refused, timeout or upstream 5xx: "unknown", never "not found".
            log.warn("member-service call failed. memberId={}, cause={}", memberId, exception.toString())
            throw MemberServiceUnavailableException(exception)
        }
    }

    // member-service answers with ApiResponse: {"success":false,"error":{"code":"MEMBER_NOT_FOUND",...}}
    private fun isMemberNotFound(exception: HttpClientErrorException.NotFound): Boolean {
        val body = runCatching { exception.getResponseBodyAs(Map::class.java) }.getOrNull()
        val error = body?.get("error") as? Map<*, *>
        return error?.get("code") == MEMBER_NOT_FOUND_CODE
    }

    companion object {
        private const val MEMBER_NOT_FOUND_CODE = "MEMBER_NOT_FOUND"
    }
}
